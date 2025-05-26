package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Verifica declarações de variável inválidas, incluindo:
 * - Variáveis declaradas com o tipo "void"
 * - Variáveis que usam keywords como ID
 */
public class InvalidVarDecl extends AnalysisVisitor {

    private static final Set<String> RESERVED_KEYWORDS = new HashSet<>(Arrays.asList(
            "class", "public", "static", "void", "main", "String", "extends", "return", 
            "int", "boolean", "if", "else", "while", "length", "true", "false", "this", "new"
    ));

    @Override
    public void buildVisitor() {
        addVisit(Kind.VAR_DECL, this::visitVarDecl);
        addVisit(Kind.PARAM, this::visitParam);
        addVisit("RegularParam", this::visitParam);
        addVisit("VarargsParam", this::visitParam);
    }

    private Void visitVarDecl(JmmNode varDecl, SymbolTable table) {
        String varName = varDecl.get("name");
        if (RESERVED_KEYWORDS.contains(varName)) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    varDecl.getLine(),
                    varDecl.getColumn(),
                    "Variable name '" + varName + "' is a reserved keyword and cannot be used as an identifier",
                    null
            ));
        }

        JmmNode typeNode = varDecl.getChild(0);
        if (typeNode.getKind().equals("VoidType")) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    typeNode.getLine(),
                    typeNode.getColumn(),
                    "Cannot declare variable '" + varName + "' with type 'void'",
                    null
            ));
        }

        return null;
    }

    private Void visitParam(JmmNode param, SymbolTable table) {
        String paramName = param.get("name");
        if (RESERVED_KEYWORDS.contains(paramName)) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    param.getLine(),
                    param.getColumn(),
                    "Parameter name '" + paramName + "' is a reserved keyword and cannot be used as an identifier",
                    null
            ));
        }

        JmmNode typeNode = param.getChild(0);
        if (typeNode.getKind().equals("VoidType")) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    typeNode.getLine(),
                    typeNode.getColumn(),
                    "Cannot declare parameter '" + paramName + "' with type 'void'",
                    null
            ));
        }

        return null;
    }
}
