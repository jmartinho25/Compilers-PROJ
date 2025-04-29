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
        JmmNode caller = methodCall.getChildren().getFirst();
        Type callerType = getExprType(caller);

        if (callerType.getName().equals("unknown")) {
            return new Type("unknown", false);
        }

        // get the method declaration that matches the method name
        var classDecl = methodCall.getAncestor(Kind.CLASS_STMT);
        if (classDecl.isPresent()) {
            var methodDecl = classDecl.get().getChildren(Kind.METHOD_DECL).stream()
                    .filter(m -> m.get("name").equals(methodCall.get("methodName")))
                    .findFirst();
            if (methodDecl.isPresent()) {
                var methodReturnType = methodDecl.get().getChildren(Kind.TYPE).getFirst().get("valueType");
                return new Type(methodReturnType, false);
            }
        }

        return new Type("unknown", false);
    }

}
