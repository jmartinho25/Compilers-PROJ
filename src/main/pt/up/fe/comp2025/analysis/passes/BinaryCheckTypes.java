package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.SpecsCheck;

/**
 * Checks if the two operands of a binary expression have compatible types.
 *
 */
public class BinaryCheckTypes extends AnalysisVisitor {

    private String currentMethod;
    private final TypeUtils typeUtils;

    public BinaryCheckTypes() {
        this.typeUtils = null;
    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.BINARY_OP, this::visitBinaryExpr);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        return null;
    }

    private Void visitBinaryExpr(JmmNode binaryExpr, SymbolTable table) {
        var leftExpr = binaryExpr.getChildren().get(0);
        var rightExpr = binaryExpr.getChildren().get(1);
        var operator = binaryExpr.get("op");
        Type leftType = getExpressionType(leftExpr, table);
        Type rightType = getExpressionType(rightExpr, table);

        if(operator.equals("+") || operator.equals("-") || operator.equals("*") || operator.equals("/")) {
            if (!leftType.getName().equals("int") || leftType.isArray() || leftType == null) {
                report(leftExpr, "Left operand of arithmetic operator must be an integer");
            }
            else if (!rightType.getName().equals("int") || rightType.isArray() || rightType == null) {
                report(rightExpr, "Right operand of arithmetic operator must be an integer");
            }
        }
        else if(operator.equals("<") || operator.equals(">") || operator.equals("<=") || operator.equals(">=")) {
            if (!leftType.getName().equals("int") || leftType.isArray() || leftType == null) {
                report(leftExpr, "Left operand of comparison operator must be an integer");
            }
            else if (!rightType.getName().equals("int") || rightType.isArray() || rightType == null) {
                report(rightExpr, "Right operand of comparison operator must be an integer");
            }
        }
        else if(operator.equals("&&") || operator.equals("||")) {
            System.out.println("oiiiiiiii");
            if (!leftType.getName().equals("boolean") || leftType.isArray() || leftType == null) {
                report(leftExpr, "Left operand of logical operator must be a boolean");
            }
            else if (!rightType.getName().equals("boolean") || rightType.isArray() || rightType == null) {
                report(rightExpr, "Right operand of logical operator must be a boolean");
            }
        }
        else if(operator.equals("==") || operator.equals("!=")) {
            if (!leftType.getName().equals(rightType.getName()) || leftType.isArray() || leftType == null) {
                report(leftExpr, "Operands of equality operator must have the same type");
            }
        }
        return null;
    }

    private Type getExpressionType(JmmNode expr, SymbolTable table) {
        switch (expr.getKind()){
            case "Integer":
                return new Type("int", false);
            case "BooleanId":
                return new Type("boolean", false);
            case "VarRefExpr":
                return getVarType(expr.get("name"), table);
            case "BinaryOp":
                String op = expr.get("op");
                return switch (op) {
                    case "+", "-", "*", "/" -> new Type("int", false);
                    case "<", ">", "<=", ">=", "&&", "||", "==", "!=" -> new Type("boolean", false);
                    case null, default -> null;
                };
            case "ArraySubscript":
                // Para acesso a arrays (array[index]), retornamos o tipo do elemento do array
                JmmNode arrayExpr = expr.getChildren().get(0);
                Type arrayType = getExpressionType(arrayExpr, table);
                if (arrayType != null && arrayType.isArray()) {
                    // O tipo do elemento é o mesmo do array, mas sem ser array
                    return new Type(arrayType.getName(), false);
                }
                return new Type("int", false); // Valor padrão para arrays de inteiros
            case "ArrayDeclaration":
                // Para declarações de array (new int[size]), retornamos array de inteiros
                return new Type("int", true);
            default:
                return new Type("int", false); // Valor padrão para evitar NullPointerException
        }
    }
    private Type getVarType(String varName, SymbolTable table) {
        // Local variables
        for (Symbol local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return local.getType();
            }
        }
        // Parameters
        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return param.getType();
            }
        }
        // Fields
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }
        return null;
    }

}
