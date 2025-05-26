package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.*;

public class OptConstProp extends AnalysisVisitor {

    private final Map<String, JmmNode> constantValues = new HashMap<>();

    @Override
    public void buildVisitor() {
        addVisit(Kind.ASSIGN_STMT, this::visitAssignment);
        addVisit(Kind.VAR_REF_EXPR, this::visitVarRef);
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
    }

    private Void visitMethodDecl(JmmNode node, SymbolTable table) {
        constantValues.clear();
        return null;
    }

    private Void visitAssignment(JmmNode node, SymbolTable table) {
        String varName = node.get("name");
        JmmNode valueExpr = node.getChildren().get(0);

        if (valueExpr.getKind().equals("Integer")) {
            constantValues.put(varName, valueExpr);
        } else if (valueExpr.getKind().equals("BooleanId")) {
            constantValues.put(varName, valueExpr);
        } else {
            constantValues.remove(varName);
        }

        return null;
    }

    private Void visitVarRef(JmmNode node, SymbolTable table) {
        String varName = node.get("name");
        
        if (constantValues.containsKey(varName)) {
            JmmNode constValue = constantValues.get(varName);
            
            JmmNode newNode;
            if (constValue.getKind().equals("Integer")) {
                newNode = new JmmNodeImpl(Arrays.asList("Integer"));
                newNode.put("value", constValue.get("value"));
            } else if (constValue.getKind().equals("BooleanId")) {
                newNode = new JmmNodeImpl(Arrays.asList("BooleanId"));
                newNode.put("value", constValue.get("value"));
            } else {
                return null;
            }

            JmmNode parent = node.getParent();
            if (parent != null) {
                int index = node.getIndexOfSelf();
                parent.removeChild(index);
                parent.add(newNode, index);
            }
        }
        
        return null;
    }
}
