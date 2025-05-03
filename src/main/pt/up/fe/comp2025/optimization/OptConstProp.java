package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OptConstProp extends AnalysisVisitor {

    // Map to store constant values per variable within a method
    private final Map<String, String> constMap = new HashMap<>();

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_CALL, this::visitMethod);
        addVisit(Kind.ASSIGN_STMT, this::visitAssignment);
        addVisit(Kind.RETURN_STMT, this::visitReturn);
        addVisit(Kind.VAR_REF_EXPR, this::visitVarRef);
    }

    private Void visitMethod(JmmNode node, SymbolTable table) {
        // Start fresh for each method
        constMap.clear();

        for (JmmNode child : node.getChildren()) {
            visit(child, table);
        }

        return null;
    }

    private Void visitAssignment(JmmNode node, SymbolTable table) {
        String varName = node.get("name");
        JmmNode value = node.getChildren().get(0);

        // Recursively visit in case value uses other variables
        visit(value, table);

        // Store constant value if it's an Integer
        if (value.getKind().equals(Kind.INTEGER.toString())) {
            constMap.put(varName, value.get("value"));
        } else if (value.getKind().equals("VarRefExpr")) {
            String refName = value.get("name");
            if (constMap.containsKey(refName)) {
                constMap.put(varName, constMap.get(refName));
            } else {
                constMap.remove(varName);
            }
        } else {
            constMap.remove(varName); // Not a constant anymore
        }

        return null;
    }

    private Void visitReturn(JmmNode node, SymbolTable table) {
        JmmNode expr = node.getChildren().get(0);

        visit(expr, table);

        if (expr.getKind().equals("VarRefExpr")) {
            String varName = expr.get("name");
            if (constMap.containsKey(varName)) {
                JmmNode newNode = new JmmNodeImpl(List.of("Integer"));
                newNode.put("value", constMap.get(varName));
                node.removeChild(0);
                node.add(newNode, 0);
            }
        }

        return null;
    }

    private Void visitVarRef(JmmNode node, SymbolTable table) {
        String varName = node.get("name");

        if (constMap.containsKey(varName)) {
            JmmNode newNode = new JmmNodeImpl(List.of("Integer"));
            newNode.put("value", constMap.get(varName));

            JmmNode parent = node.getParent();
            int index = node.getIndexOfSelf();
            parent.removeChild(index);
            parent.add(newNode, index);
        }

        return null;
    }
}
