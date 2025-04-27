package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;

import java.util.Collections;

public class JmmOptimizationImpl implements JmmOptimization {

    @Override
    public OllirResult toOllir(JmmSemanticsResult semanticsResult) {

        // Print AST structure for debugging
        System.out.println("==================== AST STRUCTURE ====================");
        printAstStructure(semanticsResult.getRootNode(), 0);
        System.out.println("=====================================================");

                
        // Create visitor that will generate the OLLIR code
        var visitor = new OllirGeneratorVisitor(semanticsResult.getSymbolTable());

        // Visit the AST and obtain OLLIR code
        var ollirCode = visitor.visit(semanticsResult.getRootNode());

        System.out.println("\n==================== OLLIR CODE ====================");
        System.out.println(ollirCode);
        System.out.println("=====================================================\n");

        //System.out.println("\nOLLIR:\n\n" + ollirCode);

        return new OllirResult(semanticsResult, ollirCode, Collections.emptyList());
    }

    @Override
    public JmmSemanticsResult optimize(JmmSemanticsResult semanticsResult) {

        //TODO: Do your AST-based optimizations here

        return semanticsResult;
    }

    @Override
    public OllirResult optimize(OllirResult ollirResult) {

        //TODO: Do your OLLIR-based optimizations here

        return ollirResult;
    }

    private void printAstStructure(JmmNode node, int depth) {
        StringBuilder indent = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            indent.append("  ");
        }

        String attributes = node.getAttributes()
                .stream()
                .map(attr -> attr + "=" + node.get(attr))
                .reduce((a, b) -> a + ", " + b)
                .orElse("");

        System.out.println(indent + "- " + node.getKind() + " [" + attributes + "]");

        for (JmmNode child : node.getChildren()) {
            printAstStructure(child, depth + 1);
        }
    }


}
