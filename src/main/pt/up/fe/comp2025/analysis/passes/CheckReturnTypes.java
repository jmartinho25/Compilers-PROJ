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
 * Checks if return types are correct and coherent.
 */
public class CheckReturnTypes extends AnalysisVisitor {

    private String currentMethod;

    public CheckReturnTypes() {

    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.RETURN_STMT, this::visitReturnStmt);
    }

    private Void visitMethodDecl(JmmNode methodNode, SymbolTable table) {
        currentMethod = methodNode.get("name"); // Assuming the method name is stored in an attribute "name"
        return null;
    }

    private Void visitReturnStmt(JmmNode method, SymbolTable table) {
        var returnType = table.getReturnType(currentMethod);
        var returnExpr = method.getChildren().getFirst();

        if (returnType == null) {
            report(method, "Method " + currentMethod + " does not have a return type");
            return null;
        }

        var typeUtils = new TypeUtils(table);
        var exprType = typeUtils.getExprType(returnExpr);

        // If the return type is from an imported class, assume it's valid
        var importedClasses = table.getImports();
        if (importedClasses.contains(returnType.getName()) || importedClasses.contains(exprType.getName()) || exprType.getName().equals("unknown")) {
            return null; // No need to check further
        }

        // Standard type check
        if (!returnType.getName().equals(exprType.getName())) {
            report(method, "Return type of method " + currentMethod + " is not compatible with the return type of the expression");
        }

        return null;
    }
}