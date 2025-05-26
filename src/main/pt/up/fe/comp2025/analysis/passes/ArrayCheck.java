package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;


import java.util.List;

/**
 * Checks if array operations are valid.
 *
 */
public class ArrayCheck extends AnalysisVisitor {

    private String currentMethod;

    public ArrayCheck() {
    }

    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.ARRAY_SUBSCRIPT, this::visitArraySubscript);
        addVisit(Kind.ARRAY_DECLARATION, this::visitArrayDeclaration);
        addVisit(Kind.WHILE_STMT, this::visitWhileStatement);
        addVisit(Kind.IF_STATEMENT, this::visitIfStatement);
        addVisit(Kind.METHOD_CALL, this::visitMethodCall);
        addVisit(Kind.ARRAY_INIT, this::visitArrayInit);
    }

    private Void visitWhileStatement(JmmNode whileStmt, SymbolTable table) {
        var condition = whileStmt.getChildren().get(0);
        Type conditionType = getExpressionType(condition, table);

        if (conditionType==null || !conditionType.getName().equals("boolean") || conditionType.isArray()) {
            report(condition, "While condition must be a boolean and not an array");
        }
        return null;
    }

    private Void visitIfStatement(JmmNode ifStmt, SymbolTable table) {
        var condition = ifStmt.getChildren().get(0);
        Type conditionType = getExpressionType(condition, table);

        if (conditionType==null || !conditionType.getName().equals("boolean") || conditionType.isArray()) {
            report(condition, "If condition must be a boolean");
        }
        return null;
    }

    private Void visitMethodDecl(JmmNode methodDecl, SymbolTable table) {
        // Guarda o nome do método atual para uso em outras funções
        currentMethod = methodDecl.get("name");
        
        // Verificar parâmetros vararg
        List<JmmNode> params = methodDecl.getChildren().stream()
            .filter(child -> child.getKind().equals("RegularParam") || child.getKind().equals("VarargsParam"))
            .toList();
        
        // Valida a posição dos varargs (deve ser o último)
        validateVarargsPosition(params);
        
        return null;
    }

    private void validateVarargsPosition(List<JmmNode> params) {
        // Verificar se há mais de um parâmetro vararg
        long varargsCount = params.stream()
            .filter(param -> param.getKind().equals("VarargsParam"))
            .count();
        
        if (varargsCount > 1) {
            report(params.get(0).getParent(), "Uma função não pode ter mais de um parâmetro vararg");
        }
        
        // Verificar se o parâmetro vararg está no final
        if (varargsCount == 1) {
            JmmNode lastParam = params.get(params.size() - 1);
            if (!lastParam.getKind().equals("VarargsParam")) {
                report(params.get(0).getParent(), "O parâmetro vararg deve ser o último parâmetro do método");
            }
        }
    }

    private Void visitMethodCall(JmmNode methodCall, SymbolTable table) {
        if (methodCall == null || methodCall.get("name") == null) {
            report(methodCall, "Method call or method name is null");
            return null;
        }
        String methodName = methodCall.get("name");
        if (!table.getMethods().contains(methodName)) {
            report(methodCall, "Call to undeclared method: " + methodName);
        }
        return null;
    }

    private Void visitArraySubscript(JmmNode arraySubscript, SymbolTable table) {
        var array = arraySubscript.getChildren().get(0);
        var index = arraySubscript.getChildren().get(1);
        Type arrayType = getExpressionType(array, table);
        Type indexType = getExpressionType(index, table);

        // Verificar se o array existe e é do tipo array
        if (arrayType == null || !arrayType.isArray()) {
            report(array, "Array access on non-array type");
            return null;
        }

        // Verificar se o índice é inteiro
        if (indexType == null || !indexType.getName().equals("int") || indexType.isArray()) {
            report(index, "Array index must be an integer");
            return null;
        }

        // Verificação especial para literais inteiros negativos
        if (index.getKind().equals("Integer")) {
            try {
                int indexValue = Integer.parseInt(index.get("value"));
                if (indexValue < 0) {
                    report(index, "Array index cannot be negative");
                }
            } catch (NumberFormatException e) {
                // Se não conseguir converter para int, ignorar esta verificação
            }
        }

        return null;
    }
    
    /**
     * Verifica se o tipo do índice é válido para acesso a array.
     * Aceita ints, expressões que retornem ints, chamadas de método que retornem ints, etc.
     */
    private boolean isValidArrayIndexType(JmmNode indexNode, Type indexType, SymbolTable table) {
        // Se o tipo já é conhecido como int, aceitar diretamente
        if (indexType != null && indexType.getName().equals("int") && !indexType.isArray()) {
            return true;
        }
        
        // Para nós literais inteiros, aceitar diretamente
        if (indexNode.getKind().equals("Integer")) {
            return true;
        }
        
        // Para chamadas de método, verificar contexto ou tipo de retorno na tabela de símbolos
        if (indexNode.getKind().equals("METHOD_CALL") || 
            indexNode.getKind().equals("ImportedMethodCall") || 
            indexNode.getKind().equals("FunctionCall")) {
            
            String methodName = indexNode.hasAttribute("name") ? indexNode.get("name") : 
                              (indexNode.hasAttribute("methodName") ? indexNode.get("methodName") : null);
            
            // Se for um método da própria classe, verificar tipo de retorno
            if (methodName != null && table.getMethods().contains(methodName)) {
                Type returnType = table.getReturnType(methodName);
                return returnType != null && returnType.getName().equals("int") && !returnType.isArray();
            }
            
            // Se for um método importado, aceitar no contexto de índice de array
            return true;
        }
        
        // Para operações aritméticas, verificar operandos
        if (indexNode.getKind().equals("BinaryOp")) {
            String op = indexNode.get("op");
            boolean isArithmeticOp = op.equals("+") || op.equals("-") || op.equals("*") || op.equals("/");
            
            return isArithmeticOp;
        }
        
        // Para referências a variáveis, verificar o tipo na tabela de símbolos
        if (indexNode.getKind().equals("VarRefExpr")) {
            String varName = indexNode.get("name");
            Type varType = getVarType(varName, table);
            
            return varType != null && varType.getName().equals("int") && !varType.isArray();
        }

        // Para operações de length em arrays, aceitar diretamente
        if (indexNode.getKind().equals("Length")) {
            return true;
        }
        
        // Se nada acima funcionar, verificamos se podemos inferir o tipo da expressão
        return false;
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

    private Void visitArrayDeclaration(JmmNode arrayDeclaration, SymbolTable table) {
        var size = arrayDeclaration.getChildren().get(0);
        Type sizeType = getExpressionType(size, table);

        // Mais flexível com declarações de array também
        boolean isValidSize = isValidArrayIndexType(size, sizeType, table);
        
        if (!isValidSize) {
            report(size, "Array size must be an integer");
        }
        return null;
    }
    
    private Type getExpressionType(JmmNode expr, SymbolTable table) {
        // Verificar se é uma referência a um parâmetro vararg
        if (expr != null && expr.getKind().equals("VarRefExpr") && currentMethod != null) {
            String varName = expr.get("name");
            
            // Procurar o parâmetro nos parâmetros do método atual
            JmmNode methodNode = findMethodNode(expr, currentMethod);
            if (methodNode != null) {
                List<JmmNode> params = methodNode.getChildren().stream()
                    .filter(child -> child.getKind().equals("VarargsParam"))
                    .toList();
                
                for (JmmNode param : params) {
                    if (param.get("name").equals(varName)) {
                        // Obter o tipo do parâmetro vararg
                        JmmNode typeNode = param.getChild(0);
                        String typeName = typeNode.get("valueType");
                        // Varargs são arrays do tipo especificado
                        return new Type(typeName, true);
                    }
                }
            }
        }
        
        if(expr==null) return null;
        switch (expr.getKind()) {
            case "Integer":
                return new Type("int", false);
            case "BooleanId":
                return new Type("boolean", false);
            case "VarRefExpr":
                return getVarType(expr.get("name"), table);
            case "ArraySubscript":
                JmmNode array = expr.getChildren().get(0);
                Type arrayType=getExpressionType(array, table);

                if (arrayType != null && arrayType.isArray()) {
                    return new Type(arrayType.getName(), false);
                }
                return null;
            case "ArrayDeclaration":
                return new Type("int", true);
            case "ArrayInit":
                return new Type("int", true);
            // Method calls - assume they return integer if used in array index context
            case "METHOD_CALL":
            case "ImportedMethodCall":
            case "FunctionCall":
                // Se o método está sendo usado como índice de array, assume-se que retorna int
                if (isUsedAsArrayIndex(expr)) {
                    return new Type("int", false);
                }
                
                String methodName = expr.hasAttribute("name") ? expr.get("name") : 
                                   (expr.hasAttribute("methodName") ? expr.get("methodName") : null);
                
                // Se é um método da própria classe, tenta obter seu tipo de retorno
                if (methodName != null && table.getMethods().contains(methodName)) {
                    return table.getReturnType(methodName);
                }
                
                // Para métodos importados, depende do contexto
                if (isUsedInArithmeticContext(expr)) {
                    return new Type("int", false);
                } else if (isUsedInLogicalContext(expr)) {
                    return new Type("boolean", false);
                }
                
                // Por padrão, assume int para maior compatibilidade
                return new Type("int", false);
                
            // Operações binárias
            case "BinaryOp":
                String op = expr.get("op");
                // Operações de comparação sempre retornam boolean
                if (op.equals("<") || op.equals(">") || op.equals("<=") || op.equals(">=") || 
                    op.equals("==") || op.equals("!=") || op.equals("&&") || op.equals("||")) {
                    return new Type("boolean", false);
                }
                // Para operações aritméticas, é int
                else if (op.equals("+") || op.equals("-") || op.equals("*") || op.equals("/")) {
                    return new Type("int", false);
                }
                return null;
            case "Length":
                // Array length operation always returns an integer
                return new Type("int", false);
            default:
                // Se não conseguimos determinar o tipo, verificamos pelo contexto
                if (isUsedAsArrayIndex(expr)) {
                    // Se usado como índice de array, assume-se que é int
                    return new Type("int", false);
                } else if (isUsedInConditionalContext(expr)) {
                    // Se usado em condição, assume-se que é boolean
                    return new Type("boolean", false);
                }
                return null;
        }
    }
    
    /**
     * Verifica se a expressão está sendo usada como índice de um array
     */
    private boolean isUsedAsArrayIndex(JmmNode expr) {
        if (expr.getParent() != null && 
            (expr.getParent().getKind().equals("ARRAY_SUBSCRIPT") || expr.getParent().getKind().equals("ArraySubscript"))) {
            // Verifica se é o segundo filho (o índice)
            return expr.getParent().getChildren().get(1) == expr;
        }
        return false;
    }
    
    /**
     * Verifica se a expressão está sendo usada em um contexto aritmético
     */
    private boolean isUsedInArithmeticContext(JmmNode expr) {
        if (expr.getParent() != null && 
            expr.getParent().getKind().equals("BinaryOp")) {
            String parentOp = expr.getParent().get("op");
            return parentOp.equals("+") || parentOp.equals("-") || 
                   parentOp.equals("*") || parentOp.equals("/");
        }
        return false;
    }
    
    /**
     * Verifica se a expressão está sendo usada em um contexto lógico
     */
    private boolean isUsedInLogicalContext(JmmNode expr) {
        if (expr.getParent() != null) {
            String parentKind = expr.getParent().getKind();
            
            if (parentKind.equals("BinaryOp")) {
                String parentOp = expr.getParent().get("op");
                return parentOp.equals("<") || parentOp.equals(">") || 
                       parentOp.equals("<=") || parentOp.equals(">=") || 
                       parentOp.equals("==") || parentOp.equals("!=") || 
                       parentOp.equals("&&") || parentOp.equals("||");
            } else if (parentKind.equals("WHILE_STMT") || 
                      parentKind.equals("IF_STATEMENT")) {
                return expr.getParent().getChildren().get(0) == expr;
            }
        }
        return false;
    }
    
    /**
     * Verifica se a expressão está sendo usada em um contexto condicional
     */
    private boolean isUsedInConditionalContext(JmmNode expr) {
        if (expr.getParent() != null) {
            String parentKind = expr.getParent().getKind();
            return parentKind.equals("WHILE_STMT") || 
                   parentKind.equals("IF_STATEMENT") || 
                   parentKind.equals("IF_STMT");
        }
        return false;
    }
    
    private Type getVarType(String varName, SymbolTable table) {
        // Verificar variáveis locais
        for (Symbol local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return local.getType();
            }
        }

        // Verificar parâmetros
        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return param.getType();
            }
        }
        
        // Verificar campos
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }
        return null;
    }

    private Void visitArrayInit(JmmNode arrayInit, SymbolTable table) {
        // Verificar se o nó pai existe e tem "name"
        if (arrayInit.getParent() != null && arrayInit.getParent().hasAttribute("name")) {
            String parentID = arrayInit.getParent().get("name");
            Symbol foundSymbol = table.getLocalVariables(currentMethod).stream()
                    .filter(symbol -> symbol.getName().equals(parentID))
                    .findFirst()
                    .orElse(null);
            
            if (foundSymbol != null) {
                if (!foundSymbol.getType().isArray()) {
                    report(arrayInit, "Symbol " + foundSymbol.getName() + " is not of type array");
                }
            }
        }

        if (!arrayInit.getKind().equals("ArrayInit")) {
            report(arrayInit, "Invalid array initialization syntax. Use 'new int[] {10, 20}' instead.");
        } else {
            List<JmmNode> children = arrayInit.getChildren();
            if (children.isEmpty()) {
                report(arrayInit, "Array initialization cannot be empty");
            }

            for (JmmNode element : children) {
                Type type = getExpressionType(element, table);
                
                // Mais flexibilidade na inicialização de arrays
                boolean isValidElement = type != null && 
                                       (type.getName().equals("int") || 
                                        isValidArrayIndexType(element, type, table));
                
                if (!isValidElement) {
                    report(arrayInit, "Array literals must have integer elements");
                }
            }
        }

        return null;
    }
    
    // Adicionar suporte para verificar atribuições a arrays
    private Void visitArrayAssign(JmmNode arrayAssign, SymbolTable table) {
        String arrayName = arrayAssign.get("name");
        JmmNode indexExpr = arrayAssign.getChildren().get(0);
        JmmNode valueExpr = arrayAssign.getChildren().get(1);
        
        // Verificar se o array existe e é do tipo array
        Type arrayType = getVarType(arrayName, table);
        if (arrayType == null || !arrayType.isArray()) {
            report(arrayAssign, "Assignment to non-array variable: " + arrayName);
            return null;
        }
        
        // Verificar se o índice é inteiro
        Type indexType = getExpressionType(indexExpr, table);
        if (indexType == null || !indexType.getName().equals("int") || indexType.isArray()) {
            report(indexExpr, "Array index must be an integer");
            return null;
        }
        
        // Verificar se o valor é compatível com o tipo do array
        Type valueType = getExpressionType(valueExpr, table);
        String elementTypeName = arrayType.getName(); // int para int[]
        
        if (valueType == null) {
            // Se não conseguimos determinar o tipo, ignorar
            return null;
        }
        
        // Verificar incompatibilidade de tipo para tipos primitivos
        if ((elementTypeName.equals("int") || elementTypeName.equals("boolean")) &&
            !elementTypeName.equals(valueType.getName())) {
            report(valueExpr, "Cannot assign value of type '" + valueType.getName() + 
                     "' to array of type '" + elementTypeName + "[]'");
        }
        
        return null;
    }
}