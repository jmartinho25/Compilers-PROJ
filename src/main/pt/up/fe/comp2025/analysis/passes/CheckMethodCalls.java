package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.sql.SQLOutput;
import java.util.Optional;

public class CheckMethodCalls extends AnalysisVisitor {
    public CheckMethodCalls() {
    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
        addVisit(Kind.IMPORTED_METHOD_CALL, this::visitImportedMethodCall);
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        // Get the method name
        var methodName = methodCall.get("methodName");

        // Get the class declaration
        var classDecl = methodCall.getAncestor(Kind.CLASS_STMT).orElse(null);
        if (classDecl == null) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    "Invalid method call: method call not inside a class",
                    null)
            );
            return null;
        }

        // Check if the method is declared in the current class
        var methodDecl = classDecl.getDescendants(Kind.METHOD_DECL)
                .stream()
                .filter(node -> node.get("name").equals(methodName))
                .findFirst()
                .orElse(null);

        if (methodDecl == null) {
            // Check if the method is declared in the superclass
            var superClass = table.getSuper();
            if (superClass != null && !superClass.isEmpty()) {
                // Assume the method exists in the superclass
                return null;
            }

            addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    "Invalid method call: method '" + methodName + "' not declared",
                    null)
            );
        }

        return null;
    }

    private Void visitImportedMethodCall(JmmNode importedMethodCall, SymbolTable table) {
        // Check if the class the method is imported from has been imported
        var importId = importedMethodCall.get("importID");

        // Get the class declaration
        var importVarDecl = importedMethodCall.getAncestor(Kind.PROGRAM)
                .get()
                .getDescendants(Kind.VAR_DECL)
                .stream()
                .filter(node -> node.get("name").equals(importId))
                .findFirst()
                .orElse(null);

        // Handle case where importVarDecl is null
        if (importVarDecl == null) {
            // if it's an imported library, no problem
            var importDecl = importedMethodCall.getAncestor(Kind.PROGRAM)
                    .get()
                    .getDescendants(Kind.IMPORT_DECL)
                    .stream()
                    .filter(node -> node.get("ID").equals(importId))
                    .findFirst()
                    .orElse(null);
            if (importDecl == null) addReport(Report.newError(
                    Stage.SEMANTIC,
                    importedMethodCall.getLine(),
                    importedMethodCall.getColumn(),
                    "Invalid method call: variable '" + importId + "' is not declared",
                    null)
            );
            return null;
        }

        // Get the class type
        var importVarTypeNode = importVarDecl.getChildren(Kind.TYPE).stream().findFirst().orElse(null);
        if (importVarTypeNode == null) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    importedMethodCall.getLine(),
                    importedMethodCall.getColumn(),
                    "Invalid method call: variable '" + importId + "' has no type information",
                    null)
            );
            return null;
        }

        var importVarType = importVarTypeNode.get("valueType");

        // If the importId is the same as the current class name, no problem
        if (!importVarType.equals(table.getClassName())) {
            // Look for import statements
            var importDecl = importedMethodCall.getAncestor(Kind.PROGRAM)
                    .get()
                    .getDescendants(Kind.IMPORT_DECL)
                    .stream()
                    .filter(node -> node.get("ID").equals(importVarType))
                    .findFirst()
                    .orElse(null);

            if (importDecl == null) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        importedMethodCall.getLine(),
                        importedMethodCall.getColumn(),
                        "Invalid method call: class '" + importVarType + "' is not imported",
                        null)
                );
            }
        }

        var classDecl = importedMethodCall.getAncestor(Kind.CLASS_STMT);
        if (classDecl.isEmpty()) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    importedMethodCall.getLine(),
                    importedMethodCall.getColumn(),
                    "Invalid method call: method call not inside a class",
                    null)
            );
            return null;
        }

        var methodName = importedMethodCall.get("methodName");
        var methodDecl = classDecl.get().getDescendants(Kind.METHOD_DECL)
                .stream()
                .filter(node -> node.get("name").equals(methodName))
                .findFirst()
                .orElse(null);

        if (methodDecl == null) {
            // Check if the method is imported from another class
            var importDecls = importedMethodCall.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.IMPORT_DECL);
            var importedClassNames = importDecls.stream().map(node -> node.get("ID")).toList();

            if (importedClassNames.contains(importVarType)) {
                return null;
            }

            // if we still haven't found the method declaration and the class is imported, or extends an imported one, assume it's correct
            var varClassDecl = importedMethodCall.getAncestor(Kind.PROGRAM).get().getDescendants(Kind.CLASS_STMT).stream().filter(node -> node.get("name").equals(importVarType)).findFirst().get();
            var superClass = varClassDecl.hasAttribute("superClass") ? varClassDecl.get("superClass") : null;
            if (superClass != null && importedMethodCall.getAncestor(Kind.IMPORT_DECL).stream().anyMatch(node -> node.get("ID").equals(superClass))) {
                return null;
            }

            if (superClass == null) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        importedMethodCall.getLine(),
                        importedMethodCall.getColumn(),
                        "Invalid method call: method '" + methodName + "' not declared",
                        null)
                );
                return null;
            }
        }

        if (methodDecl != null) {

            // Ensure method has parameters
            var param = methodDecl.getChildren(Kind.REGULAR_PARAM).stream().findFirst().orElse(null);
            if (param == null) {
                return null; // No parameters to check
            }

            var parameterTypeNode = param.getDescendants(Kind.TYPE).stream().findFirst().orElse(null);
            if (parameterTypeNode == null) {
                return null; // No parameter type to check
            }

            var parameterType = parameterTypeNode.get("valueType");

            var argument = importedMethodCall.getChildren().stream().findFirst().orElse(null);
            if (argument == null) {
                return null; // No arguments provided
            }

            var currentMethodDecl = importedMethodCall.getAncestor(Kind.METHOD_DECL).orElse(null);
            if (currentMethodDecl == null) {
                return null; // Not inside a method
            }

            // Verifica o tipo do nó de argumento
            if (argument.getKind().equals("Integer")) {
                // Para nós Integer, não precisamos verificar varDecl
                return null;
            } else if (argument.getKind().equals("VarRefExpr") && argument.hasAttribute("name")) {
                var varDecl = currentMethodDecl.getChildren(Kind.VAR_DECL)
                        .stream()
                        .filter(node -> node.get("name").equals(argument.get("name")))
                        .findFirst()
                        .orElse(null);

                if (varDecl == null) {
                    addReport(Report.newError(
                            Stage.SEMANTIC,
                            importedMethodCall.getLine(),
                            importedMethodCall.getColumn(),
                            "Invalid method call: argument variable '" + argument.get("name") + "' is not declared",
                            null)
                    );
                    return null;
                }

                var variableTypeNode = varDecl.getDescendants(Kind.TYPE).stream().findFirst().orElse(null);
                if (variableTypeNode == null) {
                    return null; // No type information for the variable
                }

                var variableType = variableTypeNode.get("valueType");

                if (!variableType.equals(parameterType)) {
                    addReport(Report.newError(
                            Stage.SEMANTIC,
                            importedMethodCall.getLine(),
                            importedMethodCall.getColumn(),
                            "Invalid method call: parameter type '" + parameterType + "' does not match variable type '" + variableType + "'",
                            null)
                    );
                }
            }
            // Para outros tipos de argumentos, como BinaryOp ou chamadas de método, não fazemos verificação
        }
        return null;
    }
}
