package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

/**
 * Verifica:
 * 1. Uso de "this" em métodos estáticos
 * 2. Acesso a fields em métodos estáticos
 */
public class StaticMethodCheck extends AnalysisVisitor {

    private boolean insideStaticMethod = false;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit("MainMethod", this::visitMainMethod);
        addVisit("Object", this::visitThisObject);
        addVisit(Kind.VAR_REF_EXPR, this::visitVarRef);
    }

    private Void visitMethodDecl(JmmNode methodDecl, SymbolTable table) {
        insideStaticMethod = false;

        // Se for "main" ou tiver algum atributo indicando que é static
        if ((methodDecl.hasAttribute("name") && methodDecl.get("name").equals("main")) || 
            (methodDecl.hasAttribute("isStatic") && Boolean.parseBoolean(methodDecl.get("isStatic")))) {
            insideStaticMethod = true;
        }

        return null;
    }

    private Void visitMainMethod(JmmNode mainMethod, SymbolTable table) {
        // O método main é sempre static
        insideStaticMethod = true;
        return null;
    }

    private Void visitThisObject(JmmNode thisNode, SymbolTable table) {
        // Verificar se 'this' está sendo usado em contexto estático
        if (insideStaticMethod) {
            // Evitar erro quando 'this' é passado como argumento
            JmmNode parent = thisNode.getParent();
            boolean isArgumentToMethod = parent != null && 
                (parent.getKind().equals(Kind.METHOD_CALL.toString()) ||
                 parent.getKind().equals("FunctionCall") ||
                 parent.getKind().equals("ImportedMethodCall"));

            // Se não for argumento de método, reportar erro
            if (!isArgumentToMethod) {
                addReport(Report.newError(
                    Stage.SEMANTIC,
                    thisNode.getLine(),
                    thisNode.getColumn(),
                    "Cannot use 'this' in a static context",
                    null
                ));
            }
        }
        return null;
    }

    private Void visitVarRef(JmmNode varRef, SymbolTable table) {
        // Se não estamos em método estático, não precisamos verificar
        if (!insideStaticMethod) {
            return null;
        }

        // Verificar se a variável é um field da classe
        String varName = varRef.get("name");
        boolean isClassField = table.getFields().stream()
            .anyMatch(field -> field.getName().equals(varName));

        if (isClassField) {
            addReport(Report.newError(
                Stage.SEMANTIC,
                varRef.getLine(),
                varRef.getColumn(),
                "Cannot access non-static field '" + varName + "' from a static context",
                null
            ));
        }

        return null;
    }
}
