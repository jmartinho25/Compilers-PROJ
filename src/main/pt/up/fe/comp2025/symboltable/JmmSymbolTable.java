package pt.up.fe.comp2025.symboltable;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.*;
import java.util.stream.Collectors;

public class JmmSymbolTable extends AJmmSymbolTable {

    private final List<String> imports;
    private final String superClass;
    private final List<Symbol> fields;
    private final String className;
    private final List<String> methods;
    private final Map<String, Type> returnTypes;
    private final Map<String, List<Symbol>> params;
    private final Map<String, List<Symbol>> locals;


    public JmmSymbolTable(String className,
                          String superClass,
                          List<String> imports,
                          List<String> methods,
                          Map<String, Type> returnTypes,
                          Map<String, List<Symbol>> params,
                          Map<String, List<Symbol>> locals,
                          List<Symbol> fields) {
        this.imports=imports;
        this.superClass = superClass;
        this.className = className;
        this.methods = methods;
        this.returnTypes = returnTypes;
        this.params = params;
        this.locals = locals;
        this.fields = fields;
    }

    @Override
    public List<String> getImports() {
        return imports;
    }

    @Override
    public String getClassName() {
        return className;
    }

    @Override
    public String getSuper() {
        return superClass;
    }

    @Override
    public List<Symbol> getFields() {
        return fields;
    }


    @Override
    public List<String> getMethods() {
        return methods;
    }


    @Override
    public Type getReturnType(String methodSignature) {
        // TODO: Simple implementation that needs to be expanded
        return returnTypes.getOrDefault(methodSignature, TypeUtils.newIntType());
    }

    @Override
    public List<Symbol> getParameters(String methodSignature) {
        List<Symbol> methodParams = params.get(methodSignature);
        return methodParams != null ? methodParams : Collections.emptyList();
    }

    @Override
    public List<Symbol> getLocalVariables(String methodSignature) {
        List<Symbol> methodLocals = locals.get(methodSignature);
        return methodLocals != null ? methodLocals : Collections.emptyList();
    }

    @Override
    public String toString() {
        return print();
    }


}
