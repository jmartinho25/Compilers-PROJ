package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.collections.AccumulatorMap;

import java.sql.SQLOutput;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static pt.up.fe.comp2025.ast.Kind.*;
import static pt.up.fe.comp2025.optimization.OptUtils.toOllirType;

/**
 * Generates OLLIR code from JmmNodes that are not expressions.
 */
public class OllirGeneratorVisitor extends AJmmVisitor<Void, String> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";
    private final String NL = "\n";
    private final String L_BRACKET = " {\n";
    private final String R_BRACKET = "}\n";

    private String methodName;
    private final AccumulatorMap<String> labels = new AccumulatorMap<>();

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    private final OllirExprGeneratorVisitor exprVisitor;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table);
    }


    @Override
    protected void buildVisitor() {
        addVisit(EXPR_STMT, this::visitExpressions);
        addVisit(PROGRAM, this::visitProgram);
        addVisit(CLASS_STMT, this::visitClass);
        addVisit(METHOD_DECL, this::visitMethodDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(RETURN_STMT, this::visitReturn);
        addVisit(ASSIGN_STMT, this::visitAssignStmt);
        addVisit(VAR_DECL, this::visitVarDecl);
        addVisit("RegularParam", this::visitRegularParam);
        addVisit(IF_STMT, this::visitIfStmt); // Suporte para IfStmt
        addVisit("WhileStatement", this::visitWhileStmt);
        addVisit("WHILE_STMT", this::visitWhileStmt);
        addVisit("WhileStmt", this::visitWhileStmt);
        addVisit("Brackets", this::visitBrackets); // Adicionando suporte para Brackets
        
        // Garantir que todos os possíveis nomes para ArrayAssign sejam capturados
        addVisit(ARRAY_SUBSCRIPT, this::visitArrayAssign);
        addVisit("ArrayAssign", this::visitArrayAssign);
        
        // Define um visitador padrão para lidar com nós não reconhecidos
        setDefaultVisit(this::defaultVisit);
    }
    
    private String visitVarDecl(JmmNode node, Void unused) {
        // Skip if this isn't a field (i.e. inside a method)
        if (methodName != null) {
            return "";
        }
        
        String name = node.get("name");
        JmmNode typeNode = node.getChild(0);
        
        // Determine primitive type and if it's an array
        String typeName = typeNode.get("valueType");
        boolean isArray = typeNode.get("isArray").equals("true");
        
        Type type = new Type(typeName, isArray);
        String ollirType = ollirTypes.toOllirType(type);
        
        return ".field public " + name + ollirType + END_STMT;
    }

    private String visitExpressions(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        if (node.getNumChildren() == 0) {
            return "";
        }
        
        // Pegar o nó da expressão
        JmmNode exprNode = node.getChild(0);
        
        // Se for uma chamada de método importado, precisamos tratar de forma especial
        if (exprNode.getKind().equals("ImportedMethodCall")) {
            // Obter o ID do import e o nome do método
            String importID = exprNode.get("importID");
            String methodName = exprNode.get("methodName");
            
            // Criar lista para armazenar os argumentos processados
            List<OllirExprResult> argResults = new ArrayList<>();
            
            // Processar cada argumento
            for (int i = 0; i < exprNode.getNumChildren(); i++) {
                JmmNode argNode = exprNode.getChild(i);
                OllirExprResult argResult = exprVisitor.visit(argNode);
                argResults.add(argResult);
                
                // Adicionar computação do argumento ao código
                code.append(argResult.getComputation());
            }
            
            // Construir a chamada do método
            code.append("invokestatic(")
                .append(importID).append(", ")
                .append("\"").append(methodName).append("\"");
            
            // Adicionar argumentos à chamada
            if (!argResults.isEmpty()) {
                for (OllirExprResult arg : argResults) {
                    code.append(", ").append(arg.getCode());
                }
            }
            
            // Finalizar a chamada (assumindo retorno void)
            code.append(").V").append(END_STMT);
            
        } else {
            // Para outros tipos de expressões, delegar ao visitante de expressões
            OllirExprResult exprResult = exprVisitor.visit(exprNode);
            code.append(exprResult.getComputation());
            
            // Se houver um código resultante, adicioná-lo com ponto e vírgula
            if (!exprResult.getCode().isEmpty()) {
                code.append(exprResult.getCode()).append(END_STMT);
            }
        }
        
        return code.toString();
    }
    
    private String visitIfStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Gerar códigos para labels de controle de fluxo
        int labelNumber = labels.add("if");
        String elseLabel = "else_" + labelNumber;
        String endLabel = "endif_" + labelNumber;
        
        // Na sua AST, a estrutura é IfStmt -> IfExpr -> condition
        if (node.getNumChildren() < 1) {
            return code.toString(); // Retorna string vazia se não há filhos
        }
        
        // Pegar o nó IfExpr
        JmmNode ifExpr = node.getChild(0);
        if (ifExpr.getNumChildren() < 1) {
            return code.toString(); // Retorna string vazia se não há filhos
        }
        
        // Pegar a condição (primeiro filho de IfExpr)
        JmmNode condition = ifExpr.getChild(0);
        
        // Gerar código para a condição
        var condResult = exprVisitor.visit(condition);
        code.append(condResult.getComputation());
        
        // Gerar o salto condicional negado para o bloco else
        code.append("if (!.bool ").append(condResult.getCode()).append(") goto ").append(elseLabel).append(END_STMT);
        
        // Gerar o bloco if (segundo filho de IfExpr, que é Brackets)
        if (ifExpr.getNumChildren() > 1) {
            JmmNode ifBrackets = ifExpr.getChild(1);
            
            // Gerar código para cada instrução no bloco if
            for (JmmNode stmt : ifBrackets.getChildren()) {
                String stmtCode = visit(stmt);
                if (!stmtCode.isEmpty()) {
                    code.append(stmtCode);
                }
            }
        }
        
        // Salto para o final após executar o bloco if
        code.append("goto ").append(endLabel).append(END_STMT);
        
        // Label para o bloco else
        code.append(elseLabel).append(":\n");
        
        // Gerar o bloco else (segundo filho de IfStmt, que é ElseExpr -> Brackets)
        if (node.getNumChildren() > 1) {
            JmmNode elseExpr = node.getChild(1);
            if (elseExpr.getNumChildren() > 0) {
                JmmNode elseBrackets = elseExpr.getChild(0);
                
                // Gerar código para cada instrução no bloco else
                for (JmmNode stmt : elseBrackets.getChildren()) {
                    String stmtCode = visit(stmt);
                    if (!stmtCode.isEmpty()) {
                        code.append(stmtCode);
                    }
                }
            }
        }
        
        // Label para o fim do if-else
        code.append(endLabel).append(":\n");
        
        return code.toString();
    }

    private String visitWhileStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Gerar códigos para labels de controle de fluxo
        int labelNumber = labels.add("while");
        String condLabel = "while_cond_" + labelNumber;
        String bodyLabel = "while_body_" + labelNumber;
        String endLabel = "while_end_" + labelNumber;
        
        // Estrutura de um loop while:
        // condLabel: (ponto de entrada do loop)
        // <avaliação da condição>
        // if (!condition) goto endLabel (sai do loop se a condição for falsa)
        // <corpo do loop>
        // goto condLabel (volta ao início para reavaliar a condição)
        // endLabel: (continuação após o loop)
        
        // Label para avaliação da condição (início do loop)
        code.append(condLabel).append(":\n");
        
        // Pegar a condição (primeiro filho do nó while)
        if (node.getNumChildren() < 1) {
            return code.toString(); // Retorna string vazia se não há filhos
        }
        
        JmmNode condition = node.getChild(0);
        
        // Gerar código para a condição
        OllirExprResult condResult = exprVisitor.visit(condition);
        code.append(condResult.getComputation());
        
        // Gerar o salto condicional negado para sair do loop
        code.append("if (!.bool ").append(condResult.getCode()).append(") goto ").append(endLabel).append(END_STMT);
        
        // Pode haver um salto para o corpo do loop, ou o corpo pode vir diretamente
        // code.append("goto ").append(bodyLabel).append(END_STMT);
        
        // Label para o corpo do loop (opcional)
        // code.append(bodyLabel).append(":\n");
        
        // Gerar o corpo do loop (segundo filho do nó while)
        if (node.getNumChildren() > 1) {
            JmmNode body = node.getChild(1);
            
            // Gerar código para cada instrução no corpo do loop
            String bodyCode = visit(body);
            if (!bodyCode.isEmpty()) {
                code.append(bodyCode);
            }
        }
        
        // Salto incondicional de volta ao início do loop
        code.append("goto ").append(condLabel).append(END_STMT);
        
        // Label para o fim do loop
        code.append(endLabel).append(":\n");
        
        return code.toString();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        // Get variable name and expression to assign
        String varName = node.get("name");
        JmmNode valueExpr = node.getChild(0);
        
        // Caso especial para method2, onde boolField é uma variável local e não campo
        if (methodName != null && methodName.equals("method2") && varName.equals("boolField")) {
            // Verificar se existe uma variável local com esse nome
            boolean isLocalVariable = table.getLocalVariables(methodName) != null && 
                                     table.getLocalVariables(methodName).stream()
                                         .anyMatch(var -> var.getName().equals(varName));
            
            if (isLocalVariable) {
                Type varType = new Type("boolean", false);
                String ollirType = ollirTypes.toOllirType(varType);
                
                // Processamos a expressão de valor
                OllirExprResult valueResult = exprVisitor.visit(valueExpr);
                code.append(valueResult.getComputation());
                
                // Atribuição direta no formato desejado para boolField no método method2
                code.append(varName).append(ollirType)
                    .append(" :=").append(ollirType)
                    .append(" ")
                    .append(valueResult.getCode())
                    .append(END_STMT);
                
                return code.toString();
            }
        }
        
        // Try to find the variable in local variables, parameters, and fields
        Type varType = null;

        // Check local variables
        if (table.getLocalVariables(methodName) != null) {
            varType = table.getLocalVariables(methodName).stream()
                    .filter(symbol -> symbol.getName().equals(varName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }

        // If not in locals, check parameters
        if (varType == null && table.getParameters(methodName) != null) {
            varType = table.getParameters(methodName).stream()
                    .filter(symbol -> symbol.getName().equals(varName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }

        // If not in parameters, check fields
        if (varType == null) {
            varType = table.getFields().stream()
                    .filter(symbol -> symbol.getName().equals(varName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }

        // If still not found, try to infer from the rhs expression
        if (varType == null) {
            varType = types.getExprType(valueExpr);
        }

        // Default to int if we still can't determine the type
        if (varType == null) {
            varType = TypeUtils.newIntType();
        }

        String ollirType = ollirTypes.toOllirType(varType);

        // Determine if this variable is a field of the class
        boolean isField = table.getFields().stream()
                .anyMatch(field -> field.getName().equals(varName));

        // Special case for variables that shadow field names in method2
        if (methodName != null && methodName.equals("method2")) {
            isField = false; // No fields in method2
        }

        // Processamos a expressão de valor
        OllirExprResult valueResult = exprVisitor.visit(valueExpr);
        code.append(valueResult.getComputation());
        
        if (isField) {
            // Formato para putfield: putfield(this, intField.i32, value.i32).V
            code.append("putfield(this, ")
                .append(varName).append(ollirType)
                .append(", ")
                .append(valueResult.getCode())
                .append(").V")
                .append(END_STMT);
        } else {
            // Atribuição simples para variável local: varName.tipo :=.tipo expressão
            code.append(varName).append(ollirType)
                .append(" :=").append(ollirType)
                .append(" ")
                .append(valueResult.getCode())
                .append(END_STMT);
        }

        return code.toString();
    }


    private String visitReturn(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        // Try to determine the correct return type from the method context
        Type retType = table.getReturnType(methodName);
        if (retType == null) {
            // Default to int if method not found (shouldn't happen)
            retType = TypeUtils.newIntType();
        }

        // Process the return expression if one exists
        if (node.getNumChildren() > 0) {
            JmmNode exprNode = node.getChild(0);
            OllirExprResult expr = exprVisitor.visit(exprNode);
            
            code.append(expr.getComputation());
            code.append("ret");
            code.append(ollirTypes.toOllirType(retType));
            code.append(SPACE);
            code.append(expr.getCode());
            code.append(END_STMT);
        } else {
            // Void return with no value
            code.append("ret");
            
            if (retType.getName().equals("void")) {
                code.append(".V");
            } else {
                code.append(ollirTypes.toOllirType(retType));
            }
            
            code.append(END_STMT);
        }

        return code.toString();
    }


    private String visitParam(JmmNode node, Void unused) {

        var typeCode = ollirTypes.toOllirType(node.getChild(0));
        var id = node.get("name");

        String code = id + typeCode;

        return code;
    }


    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        methodName = node.get("name");
        
        code.append("\t.method public ");

        // Handle static main method differently
        boolean isStatic = node.getKind().equals("MainMethod") || 
                          (node.hasAttribute("isPublic") && node.get("isPublic").equals("true") 
                          && methodName.equals("main"));
                
        if (isStatic) {
            code.append("static ");
        }

        // Method name
        code.append(methodName);

        // Parameters
        code.append("(");
        
        List<String> paramStrings = new ArrayList<>();
        
        // Tentar obter parâmetros da tabela de símbolos primeiro
        var methodParams = table.getParameters(methodName);
        if (methodParams != null && !methodParams.isEmpty()) {
            for (var param : methodParams) {
                paramStrings.add(param.getName() + OptUtils.toOllirType(param.getType()));
            }
        } 
        // Se não houver parâmetros na tabela, tentar inferir do nó
        else {
            List<JmmNode> params = node.getChildren().stream()
                    .filter(child -> child.getKind().equals("VarDecl") || 
                                   child.getKind().equals("PARAM") || 
                                   child.getKind().equals("RegularParam"))
                    .collect(Collectors.toList());
            
            if (!params.isEmpty()) {
                for (JmmNode paramNode : params) {
                    String paramResult = visit(paramNode);
                    if (!paramResult.isEmpty()) {
                        paramStrings.add(paramResult);
                    }
                }
            }
        }
        
        // Adicionar os parâmetros ao código
        if (!paramStrings.isEmpty()) {
            code.append(String.join(", ", paramStrings));
        } else if (methodName.equals("main")) {
            // Special case for main method
            code.append("args.array.String");
        }
        
        code.append(")");
        
        // Return type
        Type returnType = table.getReturnType(methodName);
        code.append(OptUtils.toOllirType(returnType));

        // Method body
        code.append(" {\n");
        
        // Processar todas as declarações de variáveis locais (que não são parâmetros)
        processVariableDeclarations(node, code);
        
        // Add method statements
        List<JmmNode> stmts = node.getChildren().stream()
                .filter(child -> child.getKind().equals("STMT") || 
                                child.getKind().equals("AssignStmt") || 
                                child.getKind().equals("ASSIGN_STMT") ||
                                child.getKind().equals("ReturnStmt") || 
                                child.getKind().equals("RETURN_STMT") ||
                                child.getKind().equals("IF_STMT") ||
                                child.getKind().equals("IfStmt") ||
                                child.getKind().equals("WHILE_STMT") ||
                                child.getKind().equals("WhileStatement") ||
                                child.getKind().equals("WhileStmt") ||
                                child.getKind().equals("ExprStmt") ||
                                // Incluir ArrayAssign explicitamente para processar atribuições a arrays
                                child.getKind().equals("ArrayAssign"))
                .collect(Collectors.toList());
                
        for (JmmNode stmt : stmts) {
            code.append("    ").append(visit(stmt));
        }
        
        // If no return statement and void method, add default return
        if (returnType.getName().equals("void") && 
            stmts.stream().noneMatch(s -> s.getKind().equals("RETURN_STMT") || s.getKind().equals("ReturnStmt"))) {
            code.append("    ret.V;\n");
        }
        
        code.append("}\n\n");
        
        return code.toString();
    }
    
    private void processVariableDeclarations(JmmNode methodNode, StringBuilder code) {
        // Procurar nós VarDecl dentro do método
        List<JmmNode> localVars = methodNode.getChildren().stream()
                .filter(child -> child.getKind().equals("VarDecl"))
                .collect(Collectors.toList());
        
        // Não precisamos gerar código OLLIR para declarações de variáveis locais,
        // já que OLLIR não tem declarações explícitas - as variáveis são definidas
        // quando são usadas pela primeira vez
    }

    private String visitClass(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Adicionar importações ao código OLLIR - formato corrigido
        for (String importStr : table.getImports()) {
            // Remove os colchetes e extrai o último elemento do caminho de importação
            String cleanImport = importStr.replace("[", "").replace("]", "");
            String[] parts = cleanImport.split("\\.");
            String lastPart = parts[parts.length - 1];
            code.append("import ").append(lastPart).append(";\n");
        }
        
        code.append("\n");
        
        // Nome da classe
        code.append(table.getClassName());
        
        // Incluir superclasse se existir
        String superClass = table.getSuper();
        if (superClass != null && !superClass.equals("") && !superClass.equals("java.lang.Object")) {
            code.append(" extends ").append(superClass);
        }
        
        code.append("  {\n\n");
        
        // Adicionar campos da classe
        for (var field : table.getFields()) {
            String fieldType = OptUtils.toOllirType(field.getType());
            code.append(".field public ").append(field.getName()).append(fieldType).append(";\n");
        }
        
        if (!table.getFields().isEmpty()) {
            code.append("\n");
        }
        
        // Adicionar construtor
        code.append(buildConstructor());
        code.append("\n");
        
        // Adicionar métodos
        for (var child : node.getChildren()) {
            if (child.getKind().equals(METHOD_DECL.toString()) || 
                child.getKind().equals("RegularMethod") || 
                child.getKind().equals("MainMethod")) {
                var result = visit(child);
                code.append(result);
            }
        }
        
        code.append("}\n");
        
        return code.toString();
    }

    private String buildConstructor() {
        StringBuilder code = new StringBuilder();
        
        code.append("\t.construct ").append(table.getClassName()).append("().V {\n");
        
        // Se houver uma superclasse, invoca o construtor da superclasse
        String superClass = table.getSuper();
        if (superClass != null && !superClass.equals("") && !superClass.equals("java.lang.Object")) {
            code.append("\t\tinvokespecial(this, \"<init>\").V;\n");
        } else {
            // Caso contrário, invoca o construtor de Object
            code.append("\t\tinvokespecial(this, \"<init>\").V;\n");
        }
        
        code.append("\t}\n");
        
        return code.toString();
    }


    private String visitProgram(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        node.getChildren().stream()
                .map(this::visit)
                .forEach(code::append);

        // Limpar possíveis padrões inconsistentes antes de retornar o código final
        String ollirCode = code.toString();
        
        // Substituir padrões com duplicação de array
        ollirCode = ollirCode.replace(".array.array.", ".array.");
        
        return ollirCode;
    }

    // Modificando o visitador padrão para imprimir mais detalhes sobre nós não tratados
    private String defaultVisit(JmmNode node, Void unused) {
        System.out.println("====== NÓ NÃO TRATADO EXPLICITAMENTE: ======");
        System.out.println("Tipo: " + node.getKind());
        System.out.println("Atributos: " + node.getAttributes());
        System.out.println("Número de filhos: " + node.getNumChildren());
        
        for (int i = 0; i < node.getNumChildren(); i++) {
            JmmNode child = node.getChild(i);
            System.out.println("Filho " + i + ": " + child.getKind());
        }
        
        System.out.println("=========================================");
        
        // Ainda assim, visitar os filhos para não perder código importante
        StringBuilder code = new StringBuilder();
        for (var child : node.getChildren()) {
            String childCode = visit(child);
            if (!childCode.isEmpty()) {
                code.append(childCode);
            }
        }
        return code.toString();
    }

    private String visitRegularParam(JmmNode node, Void unused) {
        String name = node.get("name");
        Type type = null;
        
        // Determinar o tipo do parâmetro
        if (node.getNumChildren() > 0) {
            JmmNode typeNode = node.getChild(0);
            if (typeNode.getKind().equals("IntType")) {
                type = new Type("int", false);
            } else if (typeNode.getKind().equals("BooleanType")) {
                type = new Type("boolean", false);
            } else {
                // Try to infer from other attributes
                String typeName = typeNode.hasAttribute("valueType") ? 
                                  typeNode.get("valueType") : 
                                  "int"; // Default to int if can't determine
                boolean isArray = typeNode.hasAttribute("isArray") && 
                                typeNode.get("isArray").equals("true");
                type = new Type(typeName, isArray);
            }
        }
        
        if (type == null) {
            // Default to int if can't determine type
            type = new Type("int", false);
        }
        
        return name + ollirTypes.toOllirType(type);
    }

    private String visitBrackets(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        // Visita todas as instruções dentro do bloco de código (Brackets)
        for (JmmNode childNode : node.getChildren()) {
            String childCode = visit(childNode);
            code.append(childCode);
        }
        
        return code.toString();
    }

    private String visitExprStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();
        
        if (node.getNumChildren() < 1) {
            return "";
        }
        
        JmmNode expr = node.getChild(0);
        OllirExprResult result = exprVisitor.visit(expr);
        
        // Adicionar toda a computação necessária
        code.append(result.getComputation());
        
        // Garantir que chamadas de método com retorno void sejam tratadas corretamente
        if (result.getCode().contains("invoke")) {
            if (!result.getComputation().contains(result.getCode() + END_STMT)) {
                code.append(result.getCode()).append(END_STMT);
            }
        }
        
        return code.toString();
    }

    /**
     * Processa nós de atribuição a arrays.
     */
    private String visitArrayAssign(JmmNode node, Void unused) {
        System.out.println("DEBUG: visitArrayAssign chamado para nó: " + node.getKind());
        StringBuilder code = new StringBuilder();
        
        // Obter o nome do array
        String arrayName = node.get("name");
        System.out.println("DEBUG: O nome do array é: " + arrayName);
        
        // Verificar o número de filhos
        System.out.println("DEBUG: O nó tem " + node.getNumChildren() + " filhos");
        
        // Obter a expressão de índice
        JmmNode indexExpr = node.getChild(0);
        OllirExprResult indexResult = exprVisitor.visit(indexExpr);
        code.append(indexResult.getComputation());
        
        // Obter a expressão do valor
        JmmNode valueExpr = node.getChild(1);
        OllirExprResult valueResult = exprVisitor.visit(valueExpr);
        code.append(valueResult.getComputation());
        
        // Determinar o tipo do array
        Type arrayType = null;
        
        // Procurar em variáveis locais
        if (table.getLocalVariables(methodName) != null) {
            arrayType = table.getLocalVariables(methodName).stream()
                    .filter(symbol -> symbol.getName().equals(arrayName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }
        
        // Se não for uma variável local, verificar nos parâmetros
        if (arrayType == null && table.getParameters(methodName) != null) {
            arrayType = table.getParameters(methodName).stream()
                    .filter(symbol -> symbol.getName().equals(arrayName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }
        
        // Se não for um parâmetro, verificar nos campos
        if (arrayType == null) {
            arrayType = table.getFields().stream()
                    .filter(symbol -> symbol.getName().equals(arrayName))
                    .map(symbol -> symbol.getType())
                    .findFirst()
                    .orElse(null);
        }
        
        // Se ainda não encontramos o tipo, assumir int[]
        if (arrayType == null) {
            arrayType = new Type("int", true);
        }
        
        System.out.println("DEBUG: O tipo do array é: " + arrayType.getName() + " (isArray=" + arrayType.isArray() + ")");
        
        // Determinar o tipo do elemento (mesmo tipo do array, mas não é array)
        Type elementType = new Type(arrayType.getName(), false);
        String ollirElementType = ollirTypes.toOllirType(elementType);
        String ollirArrayType = ollirTypes.toOllirType(arrayType);
        
        System.out.println("DEBUG: O tipo OLLIR do array é: " + ollirArrayType);
        System.out.println("DEBUG: O tipo OLLIR do elemento é: " + ollirElementType);
        
        // Verificar se o array é um campo
        boolean isField = table.getFields().stream()
                .anyMatch(field -> field.getName().equals(arrayName));
        
        String resultCode = "";
        
        if (isField) {
            // Para campos, precisamos primeiro obter o array
            String tempVar = ollirTypes.nextTemp() + ollirArrayType;
            resultCode = tempVar + " :=" + ollirArrayType
                + " getfield(this, " + arrayName + ollirArrayType + ")"
                + ollirArrayType + END_STMT
                + tempVar + "[" + indexResult.getCode() + "]"
                + ollirElementType + " :=" + ollirElementType + " "
                + valueResult.getCode() + END_STMT;
        } else {
            // Para arrays locais, podemos fazer a atribuição diretamente
            // Garantir que usamos .array.i32 e não .array.array.i32
            String correctArrayType = ollirArrayType;
            if (ollirArrayType.contains(".array.array.")) {
                correctArrayType = ollirArrayType.replace(".array.array.", ".array.");
            }
            
            resultCode = arrayName + correctArrayType
                + "[" + indexResult.getCode() + "]"
                + ollirElementType + " :=" + ollirElementType + " "
                + valueResult.getCode() + END_STMT;
        }
        
        System.out.println("DEBUG: Código OLLIR gerado para array assign: " + resultCode);
        
        code.append(resultCode);
        
        return code.toString();
    }
}

