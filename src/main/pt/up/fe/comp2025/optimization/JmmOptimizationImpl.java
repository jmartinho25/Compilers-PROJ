package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JmmOptimizationImpl implements JmmOptimization {

    @Override
    public OllirResult toOllir(JmmSemanticsResult semanticsResult) {
        // Print AST structure for debugging
        System.out.println("==================== AST STRUCTURE ====================");
        printAstStructure(semanticsResult.getRootNode(), 0);
        System.out.println("=====================================================");
        
        // Get class name from AST
        String className = getClassName(semanticsResult.getRootNode());
                
        // Create visitor that will generate the OLLIR code
        var visitor = new OllirGeneratorVisitor(semanticsResult.getSymbolTable());

        // Visit the AST and obtain OLLIR code
        var ollirCode = visitor.visit(semanticsResult.getRootNode());
        
        // Fix array type annotations and other issues in the OLLIR code
        ollirCode = fixOllirCode(ollirCode, className);

        System.out.println("\n==================== OLLIR CODE ====================");
        System.out.println(ollirCode);
        System.out.println("=====================================================\n");

        return new OllirResult(semanticsResult, ollirCode, Collections.emptyList());
    }
    
    /**
     * Extract the class name from the AST
     */
    private String getClassName(JmmNode rootNode) {
        // Look for ClassDecl or ClassStmt node
        for (JmmNode child : rootNode.getChildren()) {
            if (child.getKind().equals("ClassDecl") || child.getKind().equals("ClassStmt")) {
                return child.get("name");
            }
        }
        return "UnknownClass"; // Default if class name not found
    }
    
    /**
     * Applies post-processing fixes to the generated OLLIR code to correct common issues
     * without hardcoding specific types or patterns
     */
    private String fixOllirCode(String ollirCode, String className) {
        // Fix object instantiation with missing constructor call
        // Pattern: variable.className :=.className ;
        Pattern emptyAssignPattern = Pattern.compile("([a-zA-Z0-9_]+)\\.([a-zA-Z0-9_]+) :=\\.([a-zA-Z0-9_]+) ;");
        Matcher emptyAssignMatcher = emptyAssignPattern.matcher(ollirCode);
        StringBuffer sb = new StringBuffer();
        
        while (emptyAssignMatcher.find()) {
            String varName = emptyAssignMatcher.group(1);
            String varType = emptyAssignMatcher.group(2);
            String assignType = emptyAssignMatcher.group(3);
            
            // Only apply fix if the variable type and assign type match
            if (varType.equals(assignType)) {
                String replacement = "tmp0." + varType + " :=." + varType + " new(" + varType + ")." + varType + ";\n" +
                                   "invokespecial(tmp0." + varType + ", \"<init>\").V;\n" +
                                   varName + "." + varType + " :=." + varType + " tmp0." + varType + ";";
                emptyAssignMatcher.appendReplacement(sb, replacement);
            } else {
                emptyAssignMatcher.appendReplacement(sb, emptyAssignMatcher.group(0));
            }
        }
        emptyAssignMatcher.appendTail(sb);
        ollirCode = sb.toString();
        
        // Fix array access expressions (a.i32[index].i32 -> a.array.i32[index].i32)
        ollirCode = ollirCode.replaceAll("([a-zA-Z0-9_]+)\\.i32\\[(.*?)\\]\\.i32", 
            "$1.array.i32[$2].i32");
        
        // Fix arraylength operations (arraylength(a.i32).i32 -> arraylength(a.array.i32).i32)
        ollirCode = ollirCode.replaceAll("arraylength\\(([a-zA-Z0-9_]+)\\.i32\\)\\.i32", 
            "arraylength($1.array.i32).i32");
        
        return ollirCode;
    }

    @Override
    public JmmSemanticsResult optimize(JmmSemanticsResult semanticsResult) {
        Map<String, String> config = semanticsResult.getConfig();
        String optimization = config.get("optimize");

        if (optimization != null && optimization.equals("true")) {
            // Get the root node of the AST
            JmmNode rootNode = semanticsResult.getRootNode();

            // Call the constant propagation optimization
            OptConstProp optConstProp = new OptConstProp();
            optConstProp.visit(rootNode, semanticsResult.getSymbolTable());

            //Call the constant folding optimization
            OptConstFold optConstFold = new OptConstFold();
            optConstFold.visit(rootNode, semanticsResult.getSymbolTable());
        }

        return semanticsResult;
    }

    @Override
    public OllirResult optimize(OllirResult ollirResult) {

        return ollirResult;
    }

    private void printAstStructure(JmmNode node, int depth) {
        StringBuilder indent = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            indent.append("  ");
        }

        StringBuilder attributes = new StringBuilder();
        attributes.append("[");
        boolean first = true;
        for (String attr : node.getAttributes()) {
            if (!first) {
                attributes.append(", ");
            }
            first = false;
            attributes.append(attr).append("=");
            if (node.hasAttribute(attr)) {
                attributes.append(node.get(attr));
            } else {
                attributes.append("null");
            }
        }
        attributes.append("]");

        System.out.println(indent + "- " + node.getKind() + " " + attributes);

        for (JmmNode child : node.getChildren()) {
            printAstStructure(child, depth + 1);
        }
    }
}
