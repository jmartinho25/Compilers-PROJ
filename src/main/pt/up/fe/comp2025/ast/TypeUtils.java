package pt.up.fe.comp2025.ast;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

/**
 * Utility methods regarding types.
 */
public class TypeUtils {


    private final JmmSymbolTable table;

    public TypeUtils(SymbolTable table) {
        this.table = (JmmSymbolTable) table;
    }

    public static Type newIntType() {
        return new Type("int", false);
    }

    public static Type newBooleanType() {
        return new Type("boolean", false);
    }

    public static Type convertType(JmmNode typeNode) {

        // TODO: When you support new types, this must be updated
        var name = typeNode.get("valueType");
        var isArray = Boolean.parseBoolean(typeNode.get("isArray"));


        return new Type(name, isArray);
    }


    /**
     * Gets the {@link Type} of an arbitrary expression.
     *
     * @param expr
     * @return
     */
    public Type getExprType(JmmNode expr) {
        var exprKind = expr.getKind();

        switch (exprKind) {
            case "Integer":
                return new Type("int", false);
            case "BooleanId":
                return new Type("boolean", false);
            case "VarRefExpr":
                return getVariableType(expr);
            case "BinaryOp":
                String op = expr.get("op");
                if (op.equals("&&") || op.equals("||") || op.equals("<") || op.equals(">")
                        || op.equals("<=") || op.equals(">=") || op.equals("==") || op.equals("!=")) {
                    return new Type("boolean", false);
                } else {
                    return new Type("int", false);
                }
            case "Negation":
                return new Type("boolean", false);
            case "FunctionCall":
            case "ImportedMethodCall":
                return getMethodReturnType(expr);
            case "NewClass":
                return new Type(expr.get("className"), false);
            case "ArrayDeclaration":
                return new Type("int", true);
            case "ArrayInit":
                return new Type("int", true);
            case "ArraySubscript":
                return new Type("int", false);
            case "Length":
                return new Type("int", false);
            case "Object":
                return new Type("this", false);
            default:
                return new Type("unknown", false);
        }
    }

    private Type getVariableType(JmmNode varRef) {
        var classDecl = varRef.getAncestor(Kind.CLASS_STMT);
        if (classDecl.isPresent()) {
            var varDecl = classDecl.get().getDescendants(Kind.VAR_DECL).stream().filter(v -> v.get("name").equals(varRef.get("name"))).findFirst();
            if (varDecl.isPresent()) {
                return new Type(varDecl.get().getChildren(Kind.TYPE).getFirst().get("valueType"), false);
            }
        }

        if (varRef.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.PARAM).stream().anyMatch(p -> p.get("name").equals(varRef.get("name")))) {
            var param = varRef.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.PARAM).stream().filter(p -> p.get("name").equals(varRef.get("name"))).findFirst();
            if (param.isPresent()) {
                return new Type(param.get().getChildren(Kind.TYPE).getFirst().get("valueType"), false);
            }
        }

        return new Type("int", false);
    }

    private Type getMethodReturnType(JmmNode methodCall) {
        if (methodCall.getNumChildren() == 0) {
            return inferTypeFromContext(methodCall);
        }
        
        JmmNode caller = methodCall.getChildren().get(0);
        Type callerType = getExprType(caller);

        if (callerType.getName().equals("unknown")) {
            return new Type("unknown", false);
        }

        // get the method declaration that matches the method name
        var classDecl = methodCall.getAncestor(Kind.CLASS_STMT);
        if (classDecl.isPresent()) {
            var methodDecl = classDecl.get().getChildren(Kind.METHOD_DECL).stream()
                    .filter(m -> m.get("name").equals(methodCall.get("methodName")))
                    .findFirst()
                    .orElse(null);
            if (methodDecl != null) {
                if (methodDecl.getNumChildren() > 0) {
                    var typeNodes = methodDecl.getChildren(Kind.TYPE);
                    if (!typeNodes.isEmpty()) {
                        var methodReturnType = typeNodes.get(0).get("valueType");
                        return new Type(methodReturnType, false);
                    }
                }
            }
        }

        //Para métodos herdados, tentemos inferir o return type através do contexto
        return inferTypeFromContext(methodCall);
    }
    
    public Type inferTypeFromContext(JmmNode expr) {
        //Se a expressão estiver detnro de um return statement, usamos o return type do método
        JmmNode parent = expr.getParent();
        while (parent != null) {
            if (parent.getKind().equals(Kind.RETURN_STMT.toString())) {
                var methodNode = parent.getAncestor(Kind.METHOD_DECL);
                if (methodNode.isPresent()) {
                    String methodName = methodNode.get().get("name");
                    Type methodReturnType = table.getReturnType(methodName);
                    if (methodReturnType != null) {
                        return methodReturnType;
                    }
                }
                break;
            }
            
            // Se fizer parte de uma operação binária, tentamos inferir pelo operador
            if (parent.getKind().equals(Kind.BINARY_OP.toString())) {
                String op = parent.get("op");
                if (op.equals("&&") || op.equals("||") || op.equals("<") || op.equals(">")
                        || op.equals("<=") || op.equals(">=") || op.equals("==") || op.equals("!=")) {
                    return new Type("boolean", false);
                } else {
                    return new Type("int", false);
                }
            }
            
            // Se for um índice de um array
            if (parent.getKind().equals(Kind.ARRAY_SUBSCRIPT.toString()) && parent.getChildren().get(1) == expr) {
                return new Type("int", false);
            }
            
            // Se for uma condilção em if/while
            if ((parent.getKind().equals("IfExpr") || parent.getKind().equals("WhileStmt")) && 
                parent.getChildren().get(0) == expr) {
                return new Type("boolean", false);
            }
            
            parent = parent.getParent();
        }
        
        //default a int para ser um default "seguro" em muitos contextos
        return new Type("int", false);
    }

}
