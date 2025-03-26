package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.SpecsCheck;

public class AssignmentCheck extends AnalysisVisitor {

    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.ASSIGN_STMT, this::visitAssignment);
    }

    private Void visitAssignment(JmmNode assignment, SymbolTable table) {
        var varName = assignment.get("name");
        var types = assignment.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.TYPE);
        var varTypes = types.stream().filter(type -> type.getParent().hasAttribute("name") && type.getParent().get("name").equals(varName)).toList();

        if (varTypes.isEmpty()) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    assignment.getLine(),
                    assignment.getColumn(),
                    "Variable " + varName + " not declared",
                    null)
            );
            return null;
        }

        var varType = varTypes.getFirst().get("valueType");

        var expr = assignment.getChildren().getFirst();
        var typeUtils = new TypeUtils(table);
        var exprType = typeUtils.getExprType(expr);

        if (!varType.equals(exprType.getName())) {
            var valid = false;

            // if the classes are both imported, assume it's valid
            var importedClassNames = assignment.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.IMPORT_DECL).stream()
                    .map(node -> node.get("ID"))
                    .toList();
            if (importedClassNames.contains(varType) && importedClassNames.contains(exprType.getName())) {
                valid = true;
            }

            // if one of the classes is imported and the other extends it (superClass), assume it's valid
            var importedClass = importedClassNames.stream().filter(name -> name.equals(varType) || name.equals(exprType.getName())).findFirst().orElse(null);
            var classThatExtendsIt = varType.equals(importedClass) ? exprType.getName() : varType;
            var classDecl = assignment.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.CLASS_STMT).stream()
                    .filter(node -> node.get("name").equals(classThatExtendsIt))
                    .findFirst()
                    .orElse(null);

            if(classDecl != null) {
                var superClass = classDecl.hasAttribute("superClass") ? classDecl.get("superClass") : null;
                if (superClass != null && importedClassNames.contains(superClass)) {
                    valid = true;
                }
            }

            if (!valid) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        assignment.getLine(),
                        assignment.getColumn(),
                        "Variable " + varName + " is of type " + varType + " but expression is of type " + exprType.getName(),
                        null)
                );
            }
        }

        return null;
    }
}
