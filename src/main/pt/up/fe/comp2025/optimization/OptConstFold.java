package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

public class OptConstFold extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.BINARY_OP, this::visitBinaryOp);
    }

    private Void visitBinaryOp(JmmNode node, SymbolTable table) {
        JmmNode left = node.getChildren().get(0);
        JmmNode right = node.getChildren().get(1);

        if (left.getKind().equals("BinaryOp")) this.visit(left, table);
        if (right.getKind().equals("BinaryOp")) this.visit(right, table);

        left = node.getChildren().get(0);
        right = node.getChildren().get(1);

        if (left.getKind().equals("Integer") && right.getKind().equals("Integer")) {
            // Obtém os valores dos operandos
            int leftValue = Integer.parseInt(left.get("value"));
            int rightValue = Integer.parseInt(right.get("value"));
            String operator = node.get("op");

            int result;
            switch (operator) {
                case "+" -> result = leftValue + rightValue;
                case "-" -> result = leftValue - rightValue;
                case "*" -> result = leftValue * rightValue;
                case "/" -> result = rightValue != 0 ? leftValue / rightValue : 0; // Evita divisão por zero
                default -> {
                    return null; // Operador inválido ou não suportado
                }
            }

            // Substitui o nó atual pelo valor calculado
            var newNode = new JmmNodeImpl(List.of("Integer"));
            newNode.put("value", String.valueOf(result));
            replaceNode(node, newNode);
            return null;
        }
        
        // Otimização para expressões lógicas com booleanos
        else if (left.getKind().equals("BooleanId") && right.getKind().equals("BooleanId")) {
            boolean leftValue = Boolean.parseBoolean(left.get("value"));
            boolean rightValue = Boolean.parseBoolean(right.get("value"));
            String operator = node.get("op");

            boolean result;
            switch (operator) {
                case "&&" -> result = leftValue && rightValue;
                case "||" -> result = leftValue || rightValue;
                case "==" -> result = leftValue == rightValue;
                case "!=" -> result = leftValue != rightValue;
                default -> {
                    return null;
                }
            }

            var newNode = new JmmNodeImpl(List.of("BooleanId"));
            newNode.put("value", String.valueOf(result));
            replaceNode(node, newNode);
            return null;
        }

        else if (left.getKind().equals("Integer") && right.getKind().equals("Integer")) {
            int leftValue = Integer.parseInt(left.get("value"));
            int rightValue = Integer.parseInt(right.get("value"));
            String operator = node.get("op");

            boolean result;
            switch (operator) {
                case "==" -> result = leftValue == rightValue;
                case "!=" -> result = leftValue != rightValue;
                case "<" -> result = leftValue < rightValue;
                case ">" -> result = leftValue > rightValue;
                case "<=" -> result = leftValue <= rightValue;
                case ">=" -> result = leftValue >= rightValue;
                default -> {
                    return null;
                }
            }

            var newNode = new JmmNodeImpl(List.of("BooleanId"));
            newNode.put("value", String.valueOf(result));
            replaceNode(node, newNode);
        }

        return null;
    }

    private void replaceNode(JmmNode oldNode, JmmNode newNode) {
        var parentNode = oldNode.getParent();
        if (parentNode != null) {
            int index = oldNode.getIndexOfSelf();
            parentNode.removeChild(index);
            parentNode.add(newNode, index);
        }
    }
}