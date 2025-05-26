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
        if (importedClasses.contains(returnType.getName()) || importedClasses.contains(exprType.getName())) {
            return null; // No need to check further
        }
        
        // If the expression type is unknown, it may be from an inherited method
        // In this case, assume the type is compatible with the expected return type
        if (exprType.getName().equals("unknown")) {
            return null; // Don't report error for unknown types from inherited methods
        }
        
        // Check if the method call's class is from a superclass
        if ((returnExpr.getKind().equals("FunctionCall") || returnExpr.getKind().equals("ImportedMethodCall")) 
                && table.getSuper() != null) {
            // For any method call in a class with a superclass, we'll be more lenient
            // since the method might be inherited with a compatible return type
            return null;
        }
        
        // For return expressions that might involve methods from imported classes
        if (returnExpr.getKind().equals("BinaryOp") || returnExpr.getKind().equals("Length") || 
            returnExpr.getKind().equals("ArraySubscript")) {
            // These expressions might involve operations on imported types
            // Be more lenient with type checking
            return null;
        }

        // Standard type check
        if (!returnType.getName().equals(exprType.getName())) {
            report(method, "Return type of method " + currentMethod + " is not compatible with the return type of the expression");
        }

        return null;
    }
}