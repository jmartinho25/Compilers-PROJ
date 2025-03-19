package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.specs.util.SpecsCheck;

/**
 * Checks if the method calls with variable arguments are valid.
 */
public class CheckVararg extends AnalysisVisitor {

    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        return null;
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        SpecsCheck.checkNotNull(currentMethod, () -> "Expected current method to be set");

        // Check if the method call has variable arguments
        var methodName = methodCall.get("name");
        var arguments = methodCall.getChildren();

        // Assuming the last argument is the vararg
        if (!arguments.isEmpty()) {
            var lastArg = arguments.get(arguments.size() - 1);
            if (isVararg(lastArg, table)) {
                // Perform checks for vararg
                if (!isValidVararg(lastArg, table)) {
                    var message = String.format("Invalid vararg in method call '%s'.", methodName);
                    addReport(Report.newError(
                            Stage.SEMANTIC,
                            methodCall.getLine(),
                            methodCall.getColumn(),
                            message,
                            null
                    ));
                }
            }
        }

        return null;
    }

    private boolean isVararg(JmmNode arg, SymbolTable table) {
        // Check if the argument type is an array
        return arg.getKind().equals("Array");
    }

    private boolean isValidVararg(JmmNode arg, SymbolTable table) {
        // Validate the vararg type
        // For example, check if the vararg type is consistent with the method signature
        var methodSignature = table.getParameters(currentMethod);
        var lastParam = methodSignature.get(methodSignature.size() - 1);
        return lastParam.getType().isArray();
    }
}