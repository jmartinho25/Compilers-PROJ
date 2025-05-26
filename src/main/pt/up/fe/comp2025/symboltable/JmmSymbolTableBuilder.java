package pt.up.fe.comp2025.symboltable;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.SpecsCheck;

import java.util.*;

import static pt.up.fe.comp2025.ast.Kind.*;
import static pt.up.fe.comp2025.ast.TypeUtils.convertType;

public class JmmSymbolTableBuilder {

    // In case we want to already check for some semantic errors during symbol table building.
    private List<Report> reports;

    public List<Report> getReports() {
        return reports;
    }

    private static Report newError(JmmNode node, String message) {
        return Report.newError(
                Stage.SEMANTIC,
                node.getLine(),
                node.getColumn(),
                message,
                null);
    }

    public JmmSymbolTable build(JmmNode root) {
        reports = new ArrayList<>();

        // TODO: After your grammar supports more things inside the program (e.g., imports) you will have to change this
        var imports = buildImports(root);
        checkDuplicateImports(imports);
        var index = imports.isEmpty() ? 0 : imports.size();
        if (index >= root.getNumChildren()) {
            reports.add(newError(root, "Expected a class declaration"));
            // Criar uma "default symbol table"
            return new JmmSymbolTable("DefaultClass", null, new ArrayList<>(),
                    new ArrayList<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new ArrayList<>());
        }

        var classDecl = root.getChild(index);
        if (!Kind.CLASS_STMT.check(classDecl)) {
            reports.add(newError(classDecl, "Expected a class declaration: " + classDecl));
            // Criar uma "default symbol table"
            return new JmmSymbolTable("DefaultClass", null, new ArrayList<>(),
                    new ArrayList<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new ArrayList<>());
        }

        String className = classDecl.get("name");
        var methods = buildMethods(classDecl);
        checkDuplicateMethods(methods);
        var returnTypes = buildReturnTypes(classDecl);
        var params = buildParams(classDecl);
        for (Map.Entry<String, List<Symbol>> entry : params.entrySet()) {
            checkDuplicateParams(entry.getValue());
        }
        var locals = buildLocals(classDecl);
        String superClass = classDecl.hasAttribute("superClass") ? classDecl.get("superClass") : null;
        var fields = buildFields(classDecl);
        checkDuplicateFields(fields);


        // if(!reports.isEmpty()){
        //     throw new RuntimeException("Symbol table building failed with errors: " + reports);


        return new JmmSymbolTable(className, superClass, imports, methods, returnTypes, params, locals, fields);
    }


    private Map<String, Type> buildReturnTypes(JmmNode classDecl) {
        Map<String, Type> map = new HashMap<>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var name = method.get("name");
            var returnType1 = method.getObject("returnType", JmmNode.class);

            Type returnType;
            if (returnType1 == null) {
                returnType = new Type("void", false);
            } else {


                // TODO: After you add more types besides 'int', you will have to update this

                returnType = convertType(returnType1);
            }
            map.put(name, returnType);
        }

        return map;
    }


    private Map<String, List<Symbol>> buildParams(JmmNode classDecl) {
        Map<String, List<Symbol>> map = new HashMap<>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var name = method.get("name");
            var params = method.getChildren(PARAM).stream()
                    // TODO: When you support new types, this code has to be updated
                    .map(param -> {
                        var typeNode = param.getObject("returnType", JmmNode.class);
                        return new Symbol(TypeUtils.convertType(typeNode), param.get("name"));
                    })
                    .toList();

            System.out.println(params);
            map.put(name, params);
        }

        return map;
    }

    private Map<String, List<Symbol>> buildLocals(JmmNode classDecl) {

        var map = new HashMap<String, List<Symbol>>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var name = method.get("name");
            var locals = method.getChildren(VAR_DECL).stream()
                    // TODO: When you support new types, this code has to be updated
                    .map(varDecl -> new Symbol(TypeUtils.convertType(varDecl.getChild(0)), varDecl.get("name")))
                    .toList();

            // Check for duplicate local variables
            Set<String> localNames = new HashSet<>();
            for (Symbol local : locals) {
                if (!localNames.add(local.getName())) {
                    reports.add(newError(method,
                            "Duplicate local variable '" + local.getName() +
                                    "' in method '" + name + "'"));
                }
            }


            map.put(name, locals);
        }

        return map;
    }

    private List<String> buildMethods(JmmNode classDecl) {

        var methods = classDecl.getChildren(METHOD_DECL).stream()
                .map(method -> method.get("name"))
                .toList();

        return methods;
    }


    private List<String> buildImports(JmmNode root) {

        return root.getChildren(IMPORT_DECL).stream()
                .map(importNode -> importNode.get("path"))
                .toList();
    }

    private List<Symbol> buildFields(JmmNode classDecl) {
        return classDecl.getChildren(VAR_DECL).stream()
                .map(varDecl -> new Symbol(TypeUtils.convertType(varDecl.getChild(0)), varDecl.get("name")))
                .toList();
    }


    private void checkDuplicateFields(List<Symbol> fields) {
        Map<String, Symbol> fieldMap = new HashMap<>();
        for (Symbol field : fields) {
            if (fieldMap.containsKey(field.getName())) {
                reports.add(Report.newError(Stage.SEMANTIC, -1, -1, "Duplicate field declaration: " + field.getName(), null));
            }
            fieldMap.put(field.getName(), field);

        }
    }

    private void checkDuplicateMethods(List<String> methods) {
        Map<String, String> methodMap = new HashMap<>();
        for (String method : methods) {
            if (methodMap.containsKey(method)) {
                reports.add(Report.newError(Stage.SEMANTIC, -1, -1, "Duplicate method declaration: " + method, null));
            }
            methodMap.put(method, method);

        }
    }

    private void checkDuplicateParams(List<Symbol> params) {
        Map<String, Symbol> paramMap = new HashMap<>();
        for (Symbol param : params) {
            if (paramMap.containsKey(param.getName())) {
                reports.add(Report.newError(Stage.SEMANTIC, -1, -1, "Duplicate parameter declaration: " + param.getName(), null));
            }
            paramMap.put(param.getName(), param);
        }
    }

    private void checkDuplicateImports(List<String> imports) {
        Map<String, String> importMap = new HashMap<>();
        for (String importPath : imports) {
            // Extrair o nome da classe (após o último ponto)
            String[] parts = importPath.split("\\.");
            String className = parts.length > 0 ? parts[parts.length - 1] : importPath;

            // Verificar se o nome da classe já foi importado
            if (importMap.containsKey(className)) {
                reports.add(Report.newError(Stage.SEMANTIC, -1, -1,
                        "Duplicate import of class: " + className, null));
            }
            importMap.put(className, importPath);
        }
    }


}
