package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.sql.SQLOutput;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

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

        if (methodDecl != null) {
            // Verificar correspondência de argumentos
            verifyMethodArguments(methodCall, methodDecl, table);
        } else {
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

    private void verifyMethodArguments(JmmNode methodCall, JmmNode methodDecl, SymbolTable table) {
        List<JmmNode> callArgs = methodCall.getChildren();

        List<JmmNode> methodParams = methodDecl.getDescendants(Kind.PARAM)
                                     .stream()
                                     .collect(Collectors.toList());

        boolean hasVararg = methodParams.stream()
                .anyMatch(param -> param.getKind().equals("VarargsParam"));

        // Se não tiver vararg, o número de argumentos deve ser igual ao de parâmetros
        if (!hasVararg && callArgs.size() != methodParams.size()) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    "Method '" + methodDecl.get("name") + "' expects " + methodParams.size() +
                            " arguments but got " + callArgs.size(),
                    null
            ));
            return;
        }

        // Se tiver vararg, deve ter pelo menos (num_params - 1) argumentos
        if (hasVararg && callArgs.size() < methodParams.size() - 1) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    methodCall.getLine(),
                    methodCall.getColumn(),
                    "Method '" + methodDecl.get("name") + "' with varargs expects at least " +
                            (methodParams.size() - 1) + " arguments but got " + callArgs.size(),
                    null
            ));
            return;
        }

        // Verificar tipo de cada argumento não-vararg
        int regularParamsCount = hasVararg ? methodParams.size() - 1 : methodParams.size();
        for (int i = 0; i < regularParamsCount && i < callArgs.size(); i++) {
            JmmNode param = methodParams.get(i);
            JmmNode arg = callArgs.get(i);

            // Obter tipo do parâmetro
            JmmNode paramTypeNode = param.getDescendants(Kind.TYPE).stream().findFirst().orElse(null);
            if (paramTypeNode == null) continue;

            String paramTypeName = paramTypeNode.get("valueType");
            boolean isParamArray = Boolean.parseBoolean(paramTypeNode.get("isArray"));

            // Verificar compatibilidade do tipo do argumento
            checkArgumentTypeCompatibility(arg, paramTypeName, isParamArray, methodDecl.get("name"), table);
        }

        // Se houver vararg, verificar tipos dos argumentos restantes
        if (hasVararg && callArgs.size() > regularParamsCount) {
            JmmNode varargParam = methodParams.get(methodParams.size() - 1);
            JmmNode varargTypeNode = varargParam.getDescendants(Kind.TYPE).stream().findFirst().orElse(null);

            if (varargTypeNode != null) {
                String varargTypeName = varargTypeNode.get("valueType");

                for (int i = regularParamsCount; i < callArgs.size(); i++) {
                    checkArgumentTypeCompatibility(callArgs.get(i), varargTypeName, false, methodDecl.get("name"), table);
                }
            }
        }
    }

    private void checkArgumentTypeCompatibility(JmmNode arg, String expectedTypeName,
                                                boolean expectedIsArray, String methodName,
                                                SymbolTable table) {
        String argTypeName;
        boolean argIsArray;

        if (arg.getKind().equals("Integer")) {
            argTypeName = "int";
            argIsArray = false;
        } else if (arg.getKind().equals("BooleanId")) {
            argTypeName = "boolean";
            argIsArray = false;
        } else if (arg.getKind().equals("VarRefExpr")) {
            // Tentar encontrar o tipo da variável
            String varName = arg.get("name");

            // Verificar em variáveis locais, parâmetros e campos
            for (var method : table.getMethods()) {
                for (var param : table.getParameters(method)) {
                    if (param.getName().equals(varName)) {
                        argTypeName = param.getType().getName();
                        argIsArray = param.getType().isArray();

                        // Verificar compatibilidade
                        checkTypeCompatibility(arg, argTypeName, argIsArray,
                                expectedTypeName, expectedIsArray, methodName);
                        return;
                    }
                }

                for (var local : table.getLocalVariables(method)) {
                    if (local.getName().equals(varName)) {
                        argTypeName = local.getType().getName();
                        argIsArray = local.getType().isArray();

                        // Verificar compatibilidade
                        checkTypeCompatibility(arg, argTypeName, argIsArray,
                                expectedTypeName, expectedIsArray, methodName);
                        return;
                    }
                }
            }

            for (var field : table.getFields()) {
                if (field.getName().equals(varName)) {
                    argTypeName = field.getType().getName();
                    argIsArray = field.getType().isArray();

                    // Verificar compatibilidade
                    checkTypeCompatibility(arg, argTypeName, argIsArray,
                            expectedTypeName, expectedIsArray, methodName);
                    return;
                }
            }

            // Se não conseguimos determinar o tipo, assume que é compatível
            // (pode ser de uma classe importada ou super)
        }
        // Para outros tipos de argumentos, não fazemos verificação específica agora
    }

    private void checkTypeCompatibility(JmmNode arg, String argTypeName, boolean argIsArray,
                                        String expectedTypeName, boolean expectedIsArray, String methodName) {
        // Verificar incompatibilidade de array
        if (argIsArray != expectedIsArray) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    arg.getLine(),
                    arg.getColumn(),
                    "In call to method '" + methodName + "': incompatible types. " +
                            "Expected " + (expectedIsArray ? "array" : "non-array") + " but got " +
                            (argIsArray ? "array" : "non-array"),
                    null
            ));
            return;
        }

        // Verificar incompatibilidade de tipo base
        // Tipos primitivos devem corresponder exatamente
        if ((argTypeName.equals("int") || argTypeName.equals("boolean")) &&
                !argTypeName.equals(expectedTypeName)) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    arg.getLine(),
                    arg.getColumn(),
                    "In call to method '" + methodName + "': incompatible types. " +
                            "Expected '" + expectedTypeName + "' but got '" + argTypeName + "'",
                    null
            ));
        }
        // Para tipos de objeto, verificar a herança/interfaces seria necessário,
        // mas está fora do escopo desta implementação simples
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
            var importedClassNames = importDecls.stream().map(node -> node.get("ID")).collect(Collectors.toList());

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
