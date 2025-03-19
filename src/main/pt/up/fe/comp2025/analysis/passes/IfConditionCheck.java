package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;

public class IfConditionCheck extends AnalysisVisitor {
    public IfConditionCheck() {
    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.IF_STMT, this::visitIfStmt);
    }

    private Void visitIfStmt(JmmNode ifStmt, SymbolTable table) {
        /**
         * get the expression inside the if
         * get the expression type
         * if not boolean, report
         */

        System.out.println("começar");
        System.out.println(ifStmt);
        System.out.println(ifStmt.getChildren());

        var ifExpr = ifStmt.getChildren().getFirst().getChildren().getFirst();

        var typeUtils = new TypeUtils(table);
        var exprType = typeUtils.getExprType(ifExpr).getName();

        if(!exprType.equals("boolean")) {
            report(ifExpr, "If condition must be a boolean expression");
        }

        return null;
    }
}
