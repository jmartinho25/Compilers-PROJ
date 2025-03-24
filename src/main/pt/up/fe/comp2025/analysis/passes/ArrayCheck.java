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

import java.util.ArrayList;
import java.util.List;

/**
 * Checks if array operations are valid.
 *
 */
public class ArrayCheck extends AnalysisVisitor {

    private String currentMethod;



    public ArrayCheck() {

    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.ARRAY_SUBSCRIPT, this::visitArraySubscript);
        addVisit(Kind.ARRAY_DECLARATION, this::visitArrayDeclaration);
        addVisit(Kind.WHILE_STMT, this::visitWhileStatement);
        addVisit(Kind.IF_STATEMENT, this::visitIfStatement);
        addVisit(Kind.ASSIGNMENT, this::visitAssignment);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
        addVisit(Kind.ARRAY_INIT, this::visitArrayInit);
    }

    private Void visitWhileStatement(JmmNode whileStmt, SymbolTable table) {
        var condition = whileStmt.getChildren().get(0);
        Type conditionType = getExpressionType(condition, table);

        if (!conditionType.getName().equals("boolean") || conditionType.isArray()) {
            report(condition, "While condition must be a boolean and not an array");
        }
        return null;
    }

    private Void visitIfStatement(JmmNode ifStmt, SymbolTable table) {
        var condition = ifStmt.getChildren().get(0);
        Type conditionType = getExpressionType(condition, table);

        if (!conditionType.getName().equals("boolean") || conditionType.isArray()) {
            report(condition, "If condition must be a boolean");
        }
        return null;
    }

    private Void visitAssignment(JmmNode assignment, SymbolTable table) {
        var leftExpr = assignment.getChildren().get(0);
        var rightExpr = assignment.getChildren().get(1);
        Type leftType = getExpressionType(leftExpr, table);
        Type rightType = getExpressionType(rightExpr, table);

        if (!leftType.equals(rightType)) {
            report(assignment, "Incompatible types in assignment");
        }
        return null;
    }
    private  Void visitMethodDecl(JmmNode methodDecl, SymbolTable table) {
        currentMethod = methodDecl.get("name");
        return null;
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        if (methodCall == null || methodCall.get("name") == null) {
            report(methodCall, "Method call or method name is null");
            return null;
        }
        String methodName = methodCall.get("name");
        if (!table.getMethods().contains(methodName)) {
            report(methodCall, "Call to undeclared method: " + methodName);
        }
        return null;
    }

    private  Void visitArraySubscript(JmmNode arraySubscript, SymbolTable table) {
        var array = arraySubscript.getChildren().get(0);
        var index = arraySubscript.getChildren().get(1);
        Type arrayType = getExpressionType(array, table);
        Type indexType = getExpressionType(index, table);

        if (!arrayType.isArray()) {
            report(array, "Array access on non-array type");
        }
        if (!indexType.getName().equals("int")) {
            report(index, "Array index must be an integer");
        }
        return null;
    }
    private  Void visitArrayDeclaration(JmmNode arrayDeclaration, SymbolTable table) {
        var size = arrayDeclaration.getChildren().get(0);
        Type sizeType = getExpressionType(size, table);

        if (!sizeType.getName().equals("int")) {
            report(size, "Array size must be an integer");
        }
        return null;
    }
    private Type getExpressionType(JmmNode expr, SymbolTable table) {
        switch (expr.getKind()) {
            case "Integer":
                return new Type("int", false);
            case "BooleanId":
                return new Type("boolean", false);
            case "VarRefExpr":
                return getVarType(expr.get("name"), table);
            case "ArraySubscript":
                return new Type("int", false);
            case "ArrayDeclaration":
                return new Type("int", true);
            default:
                return null;
        }
    }
    private Type getVarType(String varName, SymbolTable table) {

        for (Symbol localVar : table.getLocalVariables(currentMethod)) {
            if (localVar.getName().equals(varName)) {
                return localVar.getType();
            }
        }
        // Check parameters
        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return param.getType();
            }
        }
        // Check fields
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }
        return null;
    }

    private Void visitArrayInit(JmmNode arrayInit, SymbolTable table) {
        String parentID = arrayInit.getParent().get("name");
        System.out.println(arrayInit);
        Symbol foundSymbol = table.getLocalVariables(currentMethod).stream()
                .filter(symbol -> symbol.getName().equals(parentID))
                .findFirst()
                .orElse(null);
        if (foundSymbol != null)
            if (!foundSymbol.getType().isArray())
                report(arrayInit, "Symbol " + foundSymbol.getName() + " is not of type array");


        if (arrayInit.getKind().equals("ArrayInitExpr")) {
            System.out.println("ArrayInitExpr found.");

            List<JmmNode> children = arrayInit.getChildren();
            if (children.isEmpty()) {
                report(arrayInit, "Array initialization cannot be empty");
            }

            for (JmmNode element : children) {
                Type type = getExpressionType(element, table);
                if (type == null || !type.getName().equals("int")) {
                    report(arrayInit, "Array literals must have integer elements");
                }
            }
        } else {
            report(arrayInit, "Invalid array initialization syntax. Use 'new int[] {10, 20}' instead.");
        }

        return null;
    }




}