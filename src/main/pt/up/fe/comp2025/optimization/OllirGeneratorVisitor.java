package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;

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
        addVisit("RegularParam", this::visitRegularParam);  // Adicionando suporte para RegularParam
        
        // Define um visitador padrão para lidar com nós não reconhecidos
        setDefaultVisit(this::defaultVisit);
    }
    
    private String visitVarDecl(JmmNode node, Void unused) {
        // As declarações de variáveis não geram código OLLIR direto
        // Elas são processadas durante outras operações (como atribuições)
        // Retornamos uma string vazia
        return "";
    }

    private String visitExpressions(JmmNode node, Void unused) {
        System.out.println("oi3");
        return exprVisitor.visit(node).getCode();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        // Get variable name and expression to assign
        String varName = node.get("name");
        JmmNode valueExpr = node.getChild(0);
        OllirExprResult valueResult = exprVisitor.visit(valueExpr);

        code.append(valueResult.getComputation());

        // Try to find the variable in local variables, parameters, and fields
        Type varType = null;

        // Check local variables
        varType = table.getLocalVariables(methodName).stream()
                .filter(symbol -> symbol.getName().equals(varName))
                .map(symbol -> symbol.getType())
                .findFirst()
                .orElse(null);

        // If not in locals, check parameters
        if (varType == null) {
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



        boolean isField = table.getFields().stream()
                .anyMatch(field -> field.getName().equals(varName));

        if (varType.isArray()) {
            // Generate code for array size
            String arraySize = exprVisitor.visit(valueExpr.getChild(0)).getCode();
            code.append(varName).append(ollirType)
                    .append(SPACE).append(ASSIGN).append(ollirType)
                    .append(SPACE).append("new(array, ").append(arraySize).append(").array").append(ollirType)
                    .append(END_STMT);
        } else if (isField) {
            // Use putfield for field assignment
            code.append("putfield(this, \"")
                .append(varName)
                .append("\", ")
                .append(valueResult.getCode())
                .append(")")
                .append(ollirType)
                .append(END_STMT);
        } else {
            // Simple local variable assignment
            code.append(varName).append(ollirType)
                .append(SPACE)
                .append(ASSIGN)
                .append(ollirType)
                .append(SPACE)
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
        boolean isStatic = node.hasAttribute("isPublic") && node.get("isPublic").equals("true") 
                        && methodName.equals("main");
                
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
        
        // Add method statements
        List<JmmNode> stmts = node.getChildren().stream()
                .filter(child -> child.getKind().equals("STMT") || 
                                child.getKind().equals("AssignStmt") || 
                                child.getKind().equals("ASSIGN_STMT") ||
                                child.getKind().equals("ReturnStmt") || 
                                child.getKind().equals("RETURN_STMT"))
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
        
        code.append(" {\n\n");
        
        // Adicionar campos da classe
        for (var field : table.getFields()) {
            String fieldType = OptUtils.toOllirType(field.getType());
            code.append("\t.field private ").append(field.getName()).append(fieldType).append(";\n");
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

        return code.toString();
    }

    /**
     * Default visitor. Visits every child node and return an empty string.
     *
     * @param node
     * @param unused
     * @return
     */
    private String defaultVisit(JmmNode node, Void unused) {
        for (var child : node.getChildren()) {
            visit(child);
        }

        return "";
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
}

