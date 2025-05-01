package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;

import java.lang.reflect.Array;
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
        addVisit("Length", this::visitLength); // Adicionado para processar nós Length diretamente
        addVisit("ArrayDeclaration", this::visitArrayDeclaration);
        addVisit("NewObject", this::visitNewClass); // Adicionando o visitador para NewObject
        addVisit(Kind.ARRAY_SUBSCRIPT, this::visitArraySubscript);
        
        // Add default visitor for any nodes we don't explicitly handle
        setDefaultVisit(this::defaultVisit);
    }

    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        System.out.println("oi");
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        String value = node.hasAttribute("value") ? node.get("value") : "0"; // Default to 0 if no value provided
        String code = value + ollirIntType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        System.out.println("oi2");
        var boolType = TypeUtils.newBooleanType();
        String ollirBoolType = ollirTypes.toOllirType(boolType);
        String value = node.get("value").equals("true") ? "1" : "0"; // true -> 1, false -> 0 in OLLIR
        String code = value + ollirBoolType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        System.out.println("oi3");
        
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
            // Verificar se a variável é um parâmetro
            boolean isParam = table.getParameters(methodName).stream()
                    .anyMatch(param -> param.getName().equals(id));
            
            // Verificar se a variável é local
            boolean isLocal = table.getLocalVariables(methodName) != null && table.getLocalVariables(methodName).stream()
                    .anyMatch(local -> local.getName().equals(id));
            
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
        
        // Processar argumentos da chamada
        List<OllirExprResult> argResults = new ArrayList<>();
        
        for (int i = 0; i < node.getNumChildren(); i++) {
            JmmNode argNode = node.getChild(i);
            OllirExprResult argResult = visit(argNode);
            argResults.add(argResult);
            
            // Adicionar computação necessária para o argumento
            computation.append(argResult.getComputation());
        }
        
        // Determinar o tipo de chamada de método
        boolean isVirtualCall = false;
        String returnTypeStr = ".i32"; // padrão
        
        // Verificar se estamos chamando um método em uma instância que não é da própria classe
        if (!importId.equals("ioPlus") && !importId.equals("io")) {
            // Determinar se o importId parece ser uma classe a ser usado como import (começa com maiúscula)
            if (!Character.isUpperCase(importId.charAt(0))) {
                isVirtualCall = true;
            }
        }
        
        // Determinar o tipo de retorno
        Type returnType = null;
        
        // Para métodos como "printResult" ou métodos importados, definir o tipo de retorno
        if (methodName.equals("printResult") || methodName.equals("println")) {
            returnType = new Type("void", false);
        } else {
            // Tentar inferir o tipo de retorno a partir do contexto
            // Se for um método que conhecemos (como func ou método da própria classe)
            // ele provavelmente retorna int como padrão
            returnType = new Type("int", false);
        }
        
        // Se o tipo de retorno foi determinado, usá-lo
        if (returnType != null) {
            returnTypeStr = ollirTypes.toOllirType(returnType);
        }
        
        // Construir a chamada do método
        if (isVirtualCall) {
            code.append("invokevirtual(")
                .append(importId).append(".")
                .append("ComplexArrayAccess") // Usar o tipo "ComplexArrayAccess" para variáveis com métodos virtuais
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

    private OllirExprResult defaultVisit(JmmNode node, Void unused) {
        System.out.println(node);
        return OllirExprResult.EMPTY;
    }

}
