package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.specs.util.SpecsCheck;

import java.util.List;

/**
 * Verifica se os métodos com argumentos variáveis são válidos.
 */
public class CheckVararg extends AnalysisVisitor {

    private String currentMethod;

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit("RegularParam", this::visitRegularParam);
        addVisit("VarargsParam", this::visitVarargsParam);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
        addVisit("FunctionCall", this::visitFunctionCall);
        addVisit("ImportedMethodCall", this::visitImportedMethodCall);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        
        // Verificar parâmetros vararg
        List<JmmNode> params = method.getChildren().stream()
            .filter(child -> child.getKind().equals("RegularParam") || child.getKind().equals("VarargsParam"))
            .toList();
        
        // Verificar se há mais de um parâmetro vararg
        long varargsCount = params.stream()
            .filter(param -> param.getKind().equals("VarargsParam"))
            .count();
        
        if (varargsCount > 1) {
            report(method, "Uma função não pode ter mais de um parâmetro vararg");
        }
        
        // Verificar se o parâmetro vararg está no final
        if (varargsCount == 1) {
            JmmNode lastParam = params.get(params.size() - 1);
            if (!lastParam.getKind().equals("VarargsParam")) {
                report(method, "O parâmetro vararg deve ser o último parâmetro do método");
            }
        }
        
        return null;
    }
    
    private Void visitRegularParam(JmmNode param, SymbolTable table) {
        // Nada a verificar em parâmetros regulares
        return null;
    }
    
    private Void visitVarargsParam(JmmNode param, SymbolTable table) {
        // Verificar se o tipo do parâmetro vararg é válido
        JmmNode typeNode = param.getChild(0);
        String typeName = typeNode.get("valueType");
        
        // Por enquanto, permitimos qualquer tipo para varargs
        // Se houver restrições futuras, podemos adicionar aqui
        
        return null;
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        SpecsCheck.checkNotNull(currentMethod, () -> "Expected current method to be set");
        
        // Verifica chamadas para métodos da própria classe
        String methodName = methodCall.get("name");
        
        // Se o método não for encontrado na tabela, pode ser um método herdado ou importado
        if (!table.getMethods().contains(methodName)) {
            return null;
        }
        
        // Verificar argumentos da chamada
        checkMethodArguments(methodCall, methodName, table);
        
        return null;
    }
    
    private Void visitFunctionCall(JmmNode functionCall, SymbolTable table) {
        // Para chamadas de métodos em objetos
        String methodName = functionCall.get("methodName");
        
        // Não podemos verificar tipos de argumentos para métodos que não são definidos na classe
        // já que não temos informações sobre eles
        
        return null;
    }
    
    private Void visitImportedMethodCall(JmmNode importedMethodCall, SymbolTable table) {
        // Para chamadas de métodos importados
        String importID = importedMethodCall.get("importID");
        String methodName = importedMethodCall.get("methodName");
        
        // Não podemos verificar tipos de argumentos para métodos importados
        // já que não temos informações sobre eles
        
        return null;
    }
    
    private void checkMethodArguments(JmmNode methodCall, String methodName, SymbolTable table) {
        // Obter parâmetros do método chamado
        var methodParams = table.getParameters(methodName);
        if (methodParams == null || methodParams.isEmpty()) {
            return;
        }
        
        // Obter argumentos da chamada
        var callArgs = methodCall.getChildren();
        
        // Se o último parâmetro é vararg
        boolean hasVararg = false;
        int regularParamsCount = methodParams.size();
        
        for (var method : table.getMethods()) {
            if (method.equals(methodName)) {
                // Verificar se o método tem um parâmetro vararg
                var methodNode = findMethodNode(methodCall, methodName);
                if (methodNode != null) {
                    List<JmmNode> params = methodNode.getChildren().stream()
                        .filter(child -> child.getKind().equals("RegularParam") || child.getKind().equals("VarargsParam"))
                        .toList();
                    
                    if (!params.isEmpty() && params.get(params.size() - 1).getKind().equals("VarargsParam")) {
                        hasVararg = true;
                        regularParamsCount = params.size() - 1;
                    }
                }
                break;
            }
        }
        
        // Verificar número de argumentos
        if (hasVararg) {
            // Com vararg, deve ter pelo menos os argumentos regulares
            if (callArgs.size() < regularParamsCount) {
                report(methodCall, "Número insuficiente de argumentos para o método '" + methodName + 
                     "'. Esperado pelo menos " + regularParamsCount + ", mas recebeu " + callArgs.size());
            }
        } else {
            // Sem vararg, deve ter exatamente o número de argumentos
            if (callArgs.size() != methodParams.size()) {
                report(methodCall, "Número incorreto de argumentos para o método '" + methodName + 
                     "'. Esperado " + methodParams.size() + ", mas recebeu " + callArgs.size());
            }
        }
    }
    
    private JmmNode findMethodNode(JmmNode node, String methodName) {
        // Subir na árvore até encontrar a classe
        JmmNode current = node;
        while (current != null && !current.getKind().equals("ClassStmt")) {
            current = current.getParent();
        }
        
        if (current == null) {
            return null;
        }
        
        // Procurar o método na classe
        for (JmmNode child : current.getChildren()) {
            if ((child.getKind().equals("RegularMethod") || child.getKind().equals("MainMethod")) && 
                 child.get("name").equals(methodName)) {
                return child;
            }
        }
        
        return null;
    }
}