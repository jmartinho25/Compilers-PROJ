package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;

import java.util.ArrayList;
import java.util.List;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends PreorderJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    public OllirExprGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
    }


    @Override
    protected void buildVisitor() {
        addVisit(VAR_REF_EXPR, this::visitVarRef);
        addVisit(BINARY_OP, this::visitBinExpr);
        addVisit(INTEGER, this::visitInteger);
        addVisit(BOOLEAN_ID, this::visitBoolean);
        addVisit(IMPORTED_METHOD_CALL, this::visitImportedMethodCall);
        addVisit("NewArrayExpr", this::visitNewArray);
        addVisit("LengthExpr", this::visitLengthExpr);
        addVisit("Length", this::visitLength);
        addVisit("ArrayDeclaration", this::visitArrayDeclaration);
        addVisit("NewObject", this::visitNewClass); 
        addVisit(Kind.ARRAY_SUBSCRIPT, this::visitArraySubscript);
        
        addVisit("Parentesis", this::visitParenExpr);  
        addVisit(Kind.PARENTESIS, this::visitParenExpr); 
    
        addVisit("Negation", this::visitNotExpr);  
        addVisit(Kind.NEGATION, this::visitNotExpr); 
        addVisit("Object", this::visitThisExpr);
        addVisit(Kind.OBJECT, this::visitThisExpr); 
    
        addVisit("FunctionCall", this::visitMethodCall);
        addVisit(Kind.FUNCTION_CALL, this::visitMethodCall);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
    
        // Add default visitor for any nodes we don't explicitly handle
        setDefaultVisit(this::defaultVisit);
    }

    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        String value = node.hasAttribute("value") ? node.get("value") : "0"; // Default to 0 if no value provided
        String code = value + ollirIntType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        var boolType = TypeUtils.newBooleanType();
        String ollirBoolType = ollirTypes.toOllirType(boolType);
        String value = node.get("value").equals("true") ? "1" : "0"; // true -> 1, false -> 0 in OLLIR
        String code = value + ollirBoolType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        // Para operadores lógicos &&, precisamos implementar a avaliação de curto-circuito
        String operator = node.get("op");
        if (operator.equals("&&")) {
            return generateLogicalAndExpr(node);
        } else if (operator.equals("||")) {
            return generateLogicalOrExpr(node);
        } else {
            // Para outros operadores binários regulares como <, >, +, etc.
            return generateRegularBinaryExpr(node);
        }
    }

    private OllirExprResult generateLogicalAndExpr(JmmNode node) {
        // Implementação de avaliação de curto-circuito para operador &&
        StringBuilder computation = new StringBuilder();
        
        // Avalia a primeira expressão
        OllirExprResult lhs = visit(node.getChild(0));
        // Adiciona o código computacional da primeira expressão
        computation.append(lhs.getComputation());
        
        // Cria as etiquetas necessárias para o fluxo de controle
        String bodyLabel = ollirTypes.nextTemp() + "_body";
        String endLabel = ollirTypes.nextTemp() + "_end";
        
        // Cria uma variável temporária para armazenar o resultado
        String resultType = ".bool";
        String resultVar = ollirTypes.nextTemp() + resultType;
        
        // Inicializa o resultado como false (0.bool)
        computation.append(resultVar).append(" :=").append(resultType).append(" 0")
                  .append(resultType).append(";\n");
        
        // Se a primeira expressão for true, continua para avaliar a segunda
        computation.append("if (").append(lhs.getCode()).append(") goto ")
                  .append(bodyLabel).append(";\n");
        
        // Se a primeira expressão for false, pula direto para o fim (resultado já é false)
        computation.append("goto ").append(endLabel).append(";\n");
        
        // Label para avaliar a segunda expressão
        computation.append(bodyLabel).append(":\n");
        
        // Avalia a segunda expressão
        OllirExprResult rhs = visit(node.getChild(1));
        computation.append(rhs.getComputation());
        
        // Define o resultado como o valor da segunda expressão
        computation.append(resultVar).append(" :=").append(resultType).append(" ")
                  .append(rhs.getCode()).append(";\n");
        
        // Label de fim
        computation.append(endLabel).append(":\n");
        
        return new OllirExprResult(resultVar, computation.toString());
    }

    private OllirExprResult generateLogicalOrExpr(JmmNode node) {
        // Implementação de avaliação de curto-circuito para operador ||
        StringBuilder computation = new StringBuilder();
        
        // Avalia a primeira expressão
        OllirExprResult lhs = visit(node.getChild(0));
        computation.append(lhs.getComputation());
        
        // Cria as etiquetas necessárias para o fluxo de controle
        String bodyLabel = ollirTypes.nextTemp() + "_body";
        String endLabel = ollirTypes.nextTemp() + "_end";
        
        // Cria uma variável temporária para armazenar o resultado
        String resultType = ".bool";
        String resultVar = ollirTypes.nextTemp() + resultType;
        
        // Inicializa o resultado como true (1.bool)
        computation.append(resultVar).append(" :=").append(resultType).append(" 1")
                  .append(resultType).append(";\n");
        
        // Se a primeira expressão for true, pula direto para o fim (resultado já é true)
        computation.append("if (").append(lhs.getCode()).append(") goto ")
                  .append(endLabel).append(";\n");
        
        // Se a primeira expressão for false, avalia a segunda expressão
        computation.append(bodyLabel).append(":\n");
        
        // Avalia a segunda expressão
        OllirExprResult rhs = visit(node.getChild(1));
        computation.append(rhs.getComputation());
        
        // Define o resultado como o valor da segunda expressão
        computation.append(resultVar).append(" :=").append(resultType).append(" ")
                  .append(rhs.getCode()).append(";\n");
        
        // Label de fim
        computation.append(endLabel).append(":\n");
        
        return new OllirExprResult(resultVar, computation.toString());
    }

    private OllirExprResult generateRegularBinaryExpr(JmmNode node) {
        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        computation.append(lhs.getComputation());
        computation.append(rhs.getComputation());

        String operator = node.get("op");

        String resOllirType = OptUtils.toOllirType(types.getExprType(node));
        String code = ollirTypes.nextTemp() + resOllirType;

        computation.append(code).append(SPACE)
                .append(ASSIGN).append(resOllirType).append(SPACE)
                .append(lhs.getCode()).append(SPACE)
                .append(operator).append(OptUtils.toOllirType(types.getExprType(node))).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        return new OllirExprResult(code, computation);
    }



    private OllirExprResult visitVarRef(JmmNode node, Void unused) {
        var id = node.get("name");
        Type type = types.getExprType(node);
        String ollirType = ollirTypes.toOllirType(type);

        // Determinar se esta é uma referência a um campo da classe
        boolean isField = false;
        
        // Encontrar o método atual examinando o contexto
        String methodName = getMethodNameFromContext(node);
        
        if (methodName != null) {
            // Verificar se a variável é um parâmetro - com proteção contra null
            boolean isParam = false;
            if (table.getParameters(methodName) != null) {
                isParam = table.getParameters(methodName).stream()
                        .anyMatch(param -> param.getName().equals(id));
            }
            
            // Verificar se a variável é local - com proteção contra null
            boolean isLocal = false;
            if (table.getLocalVariables(methodName) != null) {
                isLocal = table.getLocalVariables(methodName).stream()
                        .anyMatch(local -> local.getName().equals(id));
            }
            
            // Se não for nem parâmetro nem variável local, mas existir como campo, então é um campo
            if (!isParam && !isLocal) {
                isField = table.getFields().stream()
                        .anyMatch(field -> field.getName().equals(id));
            }
        } else {
            // Se o método não for conhecido, verificamos apenas se é um campo
            isField = table.getFields().stream()
                    .anyMatch(field -> field.getName().equals(id));
        }
        
        // Se for um campo, gerar código para acesso a campo
        if (isField) {
            String tempVar = ollirTypes.nextTemp() + ollirType;
            StringBuilder computation = new StringBuilder();
            
            // Formato correto para getfield: tempVar :=.tipo getfield(this, intField.i32).i32
            computation.append(tempVar).append(" :=")
                      .append(ollirType).append(" ")
                      .append("getfield(this, ")
                      .append(id).append(ollirType)
                      .append(")")
                      .append(ollirType)
                      .append(END_STMT);
            
            return new OllirExprResult(tempVar, computation.toString());
        } else {
            // Caso contrário, é uma variável local ou parâmetro
            String code = id + ollirType;
            return new OllirExprResult(code);
        }
    }
    
    /**
     * Método auxiliar para encontrar o nome do método atual percorrendo a árvore para cima
     */
    private String getMethodNameFromContext(JmmNode node) {
        // Percorrer a árvore para cima para encontrar o nó de declaração de método
        JmmNode current = node;
        
        while (current != null) {
            // Verificar se este nó é uma declaração de método
            if (current.getKind().equals("METHOD_DECL") || 
                current.getKind().equals("RegularMethod") || 
                current.getKind().equals("MainMethod")) {
                return current.get("name");
            }
            
            // Ir para o pai
            try {
                // Usar reflexão para acessar o método getParent() se estiver disponível
                java.lang.reflect.Method getParent = current.getClass().getMethod("getParent");
                current = (JmmNode) getParent.invoke(current);
            } catch (Exception e) {
                // Se não conseguir acessar o pai, tentamos através da hierarquia de contexto
                if (current.getObject("parent") != null) {
                    current = current.getObject("parent", JmmNode.class);
                } else {
                    // Se não conseguimos determinar o pai, paramos aqui
                    current = null;
                }
            }
        }
        
        return null; // Não foi possível encontrar o método
    }

    private OllirExprResult visitImportedMethodCall(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();
        StringBuilder code = new StringBuilder();
        
        // Obter o ID do import e o nome do método
        String importId = node.get("importID");
        String methodName = node.get("methodName");
        
        // Processar argumentos da chamada - verificar se o nó tem filhos
        List<OllirExprResult> argResults = new ArrayList<>();
        
        if (node.getNumChildren() > 0) {
            for (int i = 0; i < node.getNumChildren(); i++) {
                JmmNode argNode = node.getChild(i);
                OllirExprResult argResult = visit(argNode);
                argResults.add(argResult);
                
                computation.append(argResult.getComputation());
            }
        }
        
        // Determinar o tipo de chamada de método
        boolean isVirtualCall = false;
        String returnTypeStr = ".i32"; // padrão
        
        // Verificar corretamente se a chamada deve ser static ou virtual
        // 1. invokestatic: Para métodos estáticos de classes importadas sem instância
        // 2. invokevirtual: Para métodos chamados em instâncias de objetos
        
        // Métodos de classes utilitárias são geralmente static (io, ioPlus)
        if (importId.equals("ioPlus") || importId.equals("io")) {
            isVirtualCall = false; // Usar invokestatic
        } 
        // Para outros importIDs, precisamos verificar se é uma variável ou nome de classe
        else {
            if (Character.isUpperCase(importId.charAt(0))) {
                isVirtualCall = false; // Usar invokestatic para chamadas diretas em classes importadas
            } 
            else {
                isVirtualCall = true; // Usar invokevirtual para chamadas em instâncias
            }
        }
        
        // Determinar o tipo de retorno
        Type returnType = null;
        
        // Para métodos como "printResult" ou métodos importados, definir o tipo de retorno
        if (methodName.equals("printResult") || methodName.equals("println")) {
            returnType = new Type("void", false);
        } else {
            // Tentar inferir o tipo de retorno a partir do contexto
            returnType = types.inferTypeFromContext(node);
            if (returnType == null || returnType.getName().equals("unknown")) {

                returnType = new Type("int", false);
            }
        }
        
        // Se o tipo de retorno foi determinado, usá-lo
        returnTypeStr = ollirTypes.toOllirType(returnType);
        
        // Construir a chamada do método
        if (isVirtualCall) {
            code.append("invokevirtual(")
                .append(importId);
            
            // Não vamos mais usar um tipo estático "ComplexArrayAccess" para todas as chamadas virtuais
            // Em vez disso, tentamos inferir o tipo real se possível ou usamos "Object" como fallback
            String objectType = ".Object";
            
            for (var method : table.getMethods()) {
                for (var local : table.getLocalVariables(method)) {
                    if (local.getName().equals(importId)) {
                        objectType = ollirTypes.toOllirType(local.getType());
                        break;
                    }
                }
            }
            
            code.append(objectType)
                .append(", ")
                .append("\"").append(methodName).append("\"");
        } else {
            code.append("invokestatic(")
                .append(importId).append(", ")
                .append("\"").append(methodName).append("\"");
        }
        
        // Adicionar argumentos à chamada
        for (OllirExprResult argResult : argResults) {
            code.append(", ").append(argResult.getCode());
        }
        
        // Finalizar a chamada
        code.append(")").append(returnTypeStr);
        
        // Criar uma variável temporária para armazenar o resultado se não for void
        if (!returnTypeStr.equals(".V")) {
            String tempVar = ollirTypes.nextTemp() + returnTypeStr;
            StringBuilder finalComputation = new StringBuilder(computation);
            finalComputation.append(tempVar).append(" :=").append(returnTypeStr).append(" ")
                         .append(code).append(END_STMT);
            
            return new OllirExprResult(tempVar, finalComputation.toString());
        } else {
            // Método void - não retorna valor significativo
            return new OllirExprResult(code.toString(), computation.toString());
        }
    }

    private OllirExprResult visitNewArray(JmmNode node, Void unused) {
        // Obtém o tamanho do array da expressão filho
        OllirExprResult sizeExpr = visit(node.getChild(0));
        
        // Prepara a computação do tamanho
        StringBuilder computation = new StringBuilder(sizeExpr.getComputation());
        
        // Determina o tipo do array (por padrão int[])
        Type elementType = new Type("int", false);
        if (node.hasAttribute("type")) {
            elementType = new Type(node.get("type"), false);
        }
        
        Type arrayType = new Type(elementType.getName(), true);
        String ollirArrayType = ollirTypes.toOllirType(arrayType);
        
        // Gera variável temporária para armazenar o novo array
        String tempVar = ollirTypes.nextTemp() + ollirArrayType;
        
        // Adiciona a instrução de criação do array
        computation.append(tempVar).append(" :=").append(ollirArrayType)
                  .append(" new(array, ").append(sizeExpr.getCode()).append(")").append(ollirArrayType)
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }

    private OllirExprResult visitLengthExpr(JmmNode node, Void unused) {
        // Processa a expressão do array
        OllirExprResult arrayExpr = visit(node.getChild(0));
        
        // Gera uma variável temporária para armazenar o resultado do length
        StringBuilder computation = new StringBuilder(arrayExpr.getComputation());
        
        // Define o tipo do resultado como int
        String resultType = ".i32";
        String tempVar = ollirTypes.nextTemp() + resultType;
        
        // Gera a instrução arraylength
        computation.append(tempVar).append(" :=").append(resultType)
                  .append(" arraylength(").append(arrayExpr.getCode()).append(")")
                  .append(resultType).append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }
    
    private OllirExprResult visitLength(JmmNode node, Void unused) {
        // Obter a expressão do array
        if (node.getNumChildren() < 1) {
            return OllirExprResult.EMPTY;
        }
        
        JmmNode arrayNode = node.getChild(0);
        OllirExprResult arrayResult = visit(arrayNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(arrayResult.getComputation());
        
        // Criar temporário para armazenar o resultado do length
        String tempVar = ollirTypes.nextTemp() + ".i32";
        
        // Gerar instrução arraylength
        computation.append(tempVar).append(" :=.i32 ")
                  .append("arraylength(").append(arrayResult.getCode()).append(").i32")
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }
    
    private OllirExprResult visitArrayDeclaration(JmmNode node, Void unused) {
        // Obter o tamanho do array
        if (node.getNumChildren() < 1) {
            return OllirExprResult.EMPTY;
        }
        
        JmmNode sizeNode = node.getChild(0);
        OllirExprResult sizeResult = visit(sizeNode);
        
        StringBuilder computation = new StringBuilder();
        computation.append(sizeResult.getComputation());
        
        // Criar temporário para armazenar o array
        String tempVar = ollirTypes.nextTemp() + ".array.i32";
        
        // Gerar instrução de criação de array
        computation.append(tempVar).append(" :=.array.i32 ")
                  .append("new(array, ").append(sizeResult.getCode()).append(").array.i32")
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }

    private OllirExprResult visitArraySubscript(JmmNode node, Void unused) {
        // Array in Java: a[i]
        // Format in OLLIR should be: a.array.i32[i.i32].i32
        
        StringBuilder comp = new StringBuilder();
        
        // Process the array expression (left side)
        JmmNode arrayExpr = node.getChild(0);
        OllirExprResult arrayResult = visit(arrayExpr);
        comp.append(arrayResult.getComputation());
        
        // Process the index expression (right side)
        JmmNode indexExpr = node.getChild(1);
        OllirExprResult indexResult = visit(indexExpr);
        comp.append(indexResult.getComputation());
        
        // Determine the type of the array and element
        Type arrayType = types.getExprType(arrayExpr);
        Type elementType;
        
        // Handle cases where we can't determine the type correctly
        if (arrayType == null) {
            // Default to int array if type is unknown
            arrayType = new Type("int", true);
            elementType = new Type("int", false);
        } else if (!arrayType.isArray()) {
            // If for some reason we got a non-array type, try to recover
            elementType = arrayType;
            arrayType = new Type(elementType.getName(), true);
        } else {
            // Normal case: extract element type from array type
            elementType = new Type(arrayType.getName(), false);
        }
        
        String ollirElementType = ollirTypes.toOllirType(elementType);
        String ollirArrayType = ollirTypes.toOllirType(arrayType);
        
        // Generate a temporary variable for the result
        String tempVar = ollirTypes.nextTemp() + ollirElementType;
        
        // Clean the array code to ensure proper format before generating OLLIR
        String arrayCode = arrayResult.getCode();
        
        // Remove any double array types (.array.array. -> .array.)
        if (arrayCode.contains(".array.array.")) {
            arrayCode = arrayCode.replace(".array.array.", ".array.");
        }
        
        // If the array doesn't have an array type at all, add it
        if (!arrayCode.contains(".array.")) {
            // If it has a type suffix but not array
            int lastDotIndex = arrayCode.lastIndexOf('.');
            if (lastDotIndex > 0) {
                // Replace the existing type with the array type
                arrayCode = arrayCode.substring(0, lastDotIndex) + ollirArrayType;
            } else {
                // If no type suffix exists, just add the array type
                arrayCode = arrayCode + ollirArrayType;
            }
        }
        
        // Ensure index has correct integer type
        String indexCode = indexResult.getCode();
        if (!indexCode.contains(".i32")) {
            indexCode += ".i32";
        }
        
        // Generate OLLIR code for array access
        comp.append(tempVar).append(" :=").append(ollirElementType).append(" ")
            .append(arrayCode)
            .append("[").append(indexCode).append("]")
            .append(ollirElementType)
            .append(";\n");
        
        return new OllirExprResult(tempVar, comp.toString());
    }

    private OllirExprResult visitNewClass(JmmNode node, Void unused) {
        // Obter o nome da classe a ser instanciada
        String className = node.get("className");
        
        // Criar uma variável temporária para armazenar a nova instância
        String ollirType = "." + className;
        String tempVar = ollirTypes.nextTemp() + ollirType;
        
        // Construir a instrução de criação de nova instância
        StringBuilder computation = new StringBuilder();
        
        // Formato correto para criação de novo objeto: 
        // tempVar :=.className new(className).className;
        computation.append(tempVar).append(" :=")
                  .append(ollirType).append(" ")
                  .append("new(").append(className).append(")")
                  .append(ollirType)
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }

    private OllirExprResult visitParenExpr(JmmNode node, Void unused) {
        if (node.getNumChildren() < 1) {
            System.out.println("Warning: ParenExpr without inner expression encountered");
            return OllirExprResult.EMPTY;
        }
        
        JmmNode innerExpr = node.getChild(0);
        return visit(innerExpr);
    }


    private OllirExprResult visitUnaryExpr(JmmNode node, Void unused) {
        if (node.getNumChildren() < 1) {
            System.out.println("Warning: UnaryExpr without operand encountered");
            return OllirExprResult.EMPTY;
        }
        
        String operator = node.get("op");
        JmmNode operand = node.getChild(0);
        OllirExprResult operandResult = visit(operand);
        
        StringBuilder computation = new StringBuilder(operandResult.getComputation());

        Type resultType = types.getExprType(operand);
        if (resultType == null) {
            resultType = new Type("int", false);
        }
        
        String ollirType = ollirTypes.toOllirType(resultType);
        String tempVar = ollirTypes.nextTemp() + ollirType;
        
        if (operator.equals("-")) {

            computation.append(tempVar).append(" :=").append(ollirType)
                      .append(" 0").append(ollirType)
                      .append(" -").append(ollirType).append(" ")
                      .append(operandResult.getCode())
                      .append(END_STMT);
        } else if (operator.equals("+")) {
            computation.append(tempVar).append(" :=").append(ollirType)
                      .append(" ").append(operandResult.getCode())
                      .append(END_STMT);
        }
        
        return new OllirExprResult(tempVar, computation.toString());
    }


    private OllirExprResult visitNotExpr(JmmNode node, Void unused) {
        if (node.getNumChildren() < 1) {
            System.out.println("Warning: NotExpr without operand encountered");
            return OllirExprResult.EMPTY;
        }
        
        JmmNode operand = node.getChild(0);
        OllirExprResult operandResult = visit(operand);
        
        StringBuilder computation = new StringBuilder(operandResult.getComputation());
        
        String ollirType = ".bool";
        String tempVar = ollirTypes.nextTemp() + ollirType;
        

        computation.append(tempVar).append(" :=").append(ollirType)
                  .append(" 1").append(ollirType)
                  .append(" ^").append(ollirType).append(" ")
                  .append(operandResult.getCode())
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }


    private OllirExprResult visitThisExpr(JmmNode node, Void unused) {
        String className = table.getClassName();
        if (className == null || className.isEmpty()) {
            className = "Object";
        }
        
        String ollirType = "." + className;
        return new OllirExprResult("this" + ollirType);
    }

    private OllirExprResult visitMethodCall(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();
        
        if (node.getNumChildren() < 1) {
            System.out.println("Warning: MethodCall without object expression encountered");

            String defaultType = ".i32";
            String tempVar = ollirTypes.nextTemp() + defaultType;
            computation.append(tempVar).append(" :=").append(defaultType)
                     .append(" 0").append(defaultType).append(END_STMT);
            
            return new OllirExprResult(tempVar, computation.toString());
        }
        
        JmmNode objExpr = node.getChild(0);
        String methodName = node.hasAttribute("methodName") ? node.get("methodName") : "";
        
        OllirExprResult objResult = visit(objExpr);
        computation.append(objResult.getComputation());
        
        List<OllirExprResult> argResults = new ArrayList<>();
        for (int i = 1; i < node.getNumChildren(); i++) {
            JmmNode argNode = node.getChild(i);
            OllirExprResult argResult = visit(argNode);
            computation.append(argResult.getComputation());
            argResults.add(argResult);
        }
        
        boolean isStaticCall = false;
        

        if (objResult.getCode().startsWith("this.")) {
            // Verificar se o método é estático na classe atual
            isStaticCall = isMethodStatic(methodName, table);
        }
        
        Type returnType = null;

        if (objResult.getCode().startsWith("this.")) {
            for (String method : table.getMethods()) {
                if (method.equals(methodName)) {
                    returnType = table.getReturnType(method);
                    break;
                }
            }
        }

        if (returnType == null) {
            if (methodName.startsWith("is") || methodName.startsWith("has") || 
                methodName.equals("equals") || methodName.equals("contains")) {
                returnType = new Type("boolean", false);
            } else {
                returnType = new Type("int", false);
            }
        }
        
        String ollirReturnType = ollirTypes.toOllirType(returnType);
        String tempVar = ollirTypes.nextTemp() + ollirReturnType;
        
        if (isStaticCall) {
            String className = objResult.getCode().startsWith("this.") ? 
                table.getClassName() : objResult.getCode();
                
            computation.append(tempVar).append(" :=").append(ollirReturnType).append(" ")
                      .append("invokestatic(")
                      .append(className).append(", ")
                      .append("\"").append(methodName).append("\"");
        } else {
            computation.append(tempVar).append(" :=").append(ollirReturnType).append(" ")
                      .append("invokevirtual(")
                      .append(objResult.getCode()).append(", ")
                      .append("\"").append(methodName).append("\"");
        }
        
        for (OllirExprResult argResult : argResults) {
            computation.append(", ").append(argResult.getCode());
        }
        
        computation.append(")")
                  .append(ollirReturnType)
                  .append(END_STMT);
        
        return new OllirExprResult(tempVar, computation.toString());
    }
    
    private boolean isMethodStatic(String methodName, SymbolTable table) {
        // O método main é sempre static
        if (methodName.equals("main")) {
            return true;
        }
        
        return false;
    }

    private OllirExprResult defaultVisit(JmmNode node, Void unused) {
        System.out.println("WARNING: Unhandled expression type in OLLIR generation: " + node.getKind());
        System.out.println("Node attributes: " + node.getAttributes());
        System.out.println("Number of children: " + node.getNumChildren());

        if (node.getNumChildren() > 0) {
            System.out.println("Attempting to visit first child as fallback...");
            return visit(node.getChild(0));
        }

        return OllirExprResult.EMPTY;
    }

}
