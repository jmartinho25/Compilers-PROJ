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
        // Verifica se os dois operandos são inteiros constantes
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

            // Calcula o resultado da operação

            int result;
            switch (operator) {
                case "+" -> result = leftValue + rightValue;
                case "-" -> result = leftValue - rightValue;
                case "*" -> result = leftValue * rightValue;
                case "/" -> result = rightValue != 0 ? leftValue / rightValue : 0; // Evita divisão por zero
                default -> {
                    return null; // Operador inválido
                }
            }


            // Substitui o nó atual pelo valor calculado
            var newNode = new JmmNodeImpl(List.of("Integer"));

            newNode.put("value", String.valueOf(result));
            var parentNode = node.getParent();

            int i= node.getIndexOfSelf();
            parentNode.removeChild(i);
            parentNode.add(newNode, i);

            return null;
        }
        return null;
    }
}