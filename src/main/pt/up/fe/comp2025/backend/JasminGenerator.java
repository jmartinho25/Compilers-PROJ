package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import org.specs.comp.ollir.type.*;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Generates Jasmin code from an OllirResult.
 * <p>
 * One JasminGenerator instance per OllirResult.
 */
public class JasminGenerator {

    private static final String NL = "\n";
    private static final String TAB = "   ";

    private final OllirResult ollirResult;

    List<Report> reports;

    String code;

    Method currentMethod;


    private Map<String,Integer> MaxLocals=new HashMap<>();
    private Map<String,Integer> MaxStacks=new HashMap<>();

    private final JasminUtils types;

    private final FunctionClassMap<TreeNode, String> generators;

    public JasminGenerator(OllirResult ollirResult) {
        this.ollirResult = ollirResult;

        reports = new ArrayList<>();
        code = null;
        currentMethod = null;

        types = new JasminUtils(ollirResult);

        this.generators = new FunctionClassMap<>();
        generators.put(ClassUnit.class, this::generateClassUnit);
        generators.put(Method.class, this::generateMethod);
        generators.put(AssignInstruction.class, this::generateAssign);
        generators.put(SingleOpInstruction.class, this::generateSingleOp);
        generators.put(LiteralElement.class, this::generateLiteral);
        generators.put(Operand.class, this::generateOperand);
        generators.put(BinaryOpInstruction.class, this::generateBinaryOp);
        generators.put(ReturnInstruction.class, this::generateReturn);
        generators.put(SingleOpCondInstruction.class, this::generateSingleOpCond);
        generators.put(GotoInstruction.class, this::generateGoto);
        generators.put(NewInstruction.class, this::generateNew);
        //generators.put(InvokeStaticInstruction.class, this::generateInvokeStatic);
        generators.put(PutFieldInstruction.class, this::generatePutField);
        generators.put(GetFieldInstruction.class, this::generateGetField);
        generators.put(CallInstruction.class, this::generateCall);
        generators.put(InvokeVirtualInstruction.class, this::generateCall);
        generators.put(InvokeSpecialInstruction.class, this::generateCall);
        generators.put(InvokeStaticInstruction.class, this::generateCall);
        generators.put(OpCondInstruction.class, this::generateOpCond);
        generators.put(UnaryOpInstruction.class, this::generateUnaryOp);
        generators.put(ArrayLengthInstruction.class, this::generateArrayLenght);
    }

    private String apply(TreeNode node) {
        var code = new StringBuilder();

        // Print the corresponding OLLIR code as a comment
        //code.append("; ").append(node).append(NL);

        code.append(generators.apply(node));

        return code.toString();
    }


    public List<Report> getReports() {
        return reports;
    }

    public String build() {

        // This way, build is idempotent
        if (code == null) {
            code = apply(ollirResult.getOllirClass());
        }

        return code;
    }


    private String generateClassUnit(ClassUnit unidadeClasse) {
        StringBuilder codigo = new StringBuilder();

        // Definir nome da classe
        String nomeClasse = ollirResult.getOllirClass().getClassName();
        codigo.append(".class ").append(nomeClasse).append(NL).append(NL);

        // Determinar superclasse
        String superClasse = unidadeClasse.getSuperClass();
        String nomeSuperClasse = (superClasse != null) ? superClasse : "java/lang/Object";
        codigo.append(".super ").append(nomeSuperClasse).append(NL).append(NL);

        // Adicionar campos
        List<Field> campos = unidadeClasse.getFields();
        for (Field campo : campos) {
            String modificador = types.getModifier(campo.getFieldAccessModifier());
            String tipoCampo = types.getJasminType(campo.getFieldType());
            codigo.append(".field ")
                    .append(modificador)
                    .append(campo.getFieldName())
                    .append(" ")
                    .append(tipoCampo)
                    .append(NL);
        }
        if (!campos.isEmpty()) {
            codigo.append(NL);
        }

        // Criar construtor padrão
        String construtorPadrao = String.format(
                """
                ; Construtor padrão
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """,
                nomeSuperClasse
        );
        codigo.append(construtorPadrao).append(NL);

        // Gerar métodos
        List<Method> metodos = ollirResult.getOllirClass().getMethods();
        for (Method metodo : metodos) {
            if (metodo.isConstructMethod()) {
                continue;
            }
            MethodLimits(metodo);
            codigo.append(apply(metodo));
        }

        return codigo.toString();
    }

    private void MethodLimits(Method method) {
        int locals = method.getParams().size() + 1; // +1 para 'this'

        for (Map.Entry<String, Descriptor> variable : method.getVarTable().entrySet()) {
            int regIndex = variable.getValue().getVirtualReg();
            if (regIndex + 1 > locals) {
                locals = regIndex + 1;
            }
        }

        MaxLocals.put(method.getMethodName(), locals);
        MaxStacks.put(method.getMethodName(), MaxStackSize(method));
    }

    private int MaxStackSize(Method method) {
        int stackAtual = 0;
        int maiorStack = 0;

        for (Instruction instrucao : method.getInstructions()) {
            int variacao = StackChange(instrucao);
            stackAtual += variacao;

            if (stackAtual < 0) {
                stackAtual = 0;
            }

            if (stackAtual > maiorStack) {
                maiorStack = stackAtual;
            }
        }

        int minimoStack = MinStackSize(method);
        return Math.max(maiorStack, minimoStack); // Garante espaço para return
    }

    private int MinStackSize(Method method) {
        int minimo = 1; // valor base para operações simples

        for (Instruction instr : method.getInstructions()) {

            if (instr instanceof CallInstruction chamada) {
                int argumentos = chamada.getOperands().size() - 2;

                if (chamada instanceof InvokeVirtualInstruction || chamada instanceof InvokeSpecialInstruction) {
                    minimo += Math.max(minimo, 3 + argumentos);
                } else if (chamada instanceof InvokeStaticInstruction) {
                    minimo += Math.max(minimo, 2 + argumentos);
                } else if (chamada instanceof NewInstruction) {
                    minimo += Math.max(minimo, 3);
                }

            } else if (instr instanceof BinaryOpInstruction) {
                minimo = Math.max(minimo, 3);

            } else if (instr instanceof AssignInstruction atribuicao) {
                if (atribuicao.getDest() instanceof ArrayOperand) {
                    minimo = Math.max(minimo, 4);
                }
            }
        }

        return minimo;
    }


    private int StackChange(Instruction inst) {
        if(inst instanceof AssignInstruction assign) {
            Element lhs=assign.getDest();
            Instruction rhs=assign.getRhs();
            if(lhs instanceof Operand) {
                return StackChange(rhs);
            }else{
                return StackChange(rhs)- 1;
            }
        }
        if(inst instanceof BinaryOpInstruction binaryOp) {
            return 1;
        }
        if (inst instanceof UnaryOpInstruction unaryOp) {
            return 0; // Unary operations pop one value and push one value, so no change
        }

        if(inst instanceof CallInstruction call){
            int argsSize = call.getOperands().size() -2;
            boolean hasReturn = !(call.getReturnType() instanceof BuiltinType) ||  ((BuiltinType) call.getReturnType()).getKind() != BuiltinKind.VOID;
            if (call instanceof InvokeVirtualInstruction ||call instanceof InvokeSpecialInstruction) {
                return (1+argsSize)-(hasReturn ? 0 : 1 + argsSize);
            }else if(call instanceof InvokeStaticInstruction){
                return argsSize - (hasReturn?argsSize-1:argsSize);
            }else if(call instanceof NewInstruction){
                Type returnType = call.getReturnType();
                if(returnType instanceof ArrayType){
                    return 1; // New array instruction pushes the array reference
                }else{
                    return 2;
                }
            }
        }
        if(inst instanceof ReturnInstruction returnInst){
            return 0;
        }
        if(inst instanceof CondBranchInstruction condBranch){
            return 1;
        }
        if(inst instanceof SingleOpInstruction singleOp) {
            return 1;
        }
        if(inst instanceof ArrayLengthInstruction arrayLengthInstruction) {
            return 1;
        }
        if(inst instanceof GetFieldInstruction getFieldInstruction) {
            return 1;
        }
        if(inst instanceof PutFieldInstruction putFieldInstruction) {
            return 1;
        }
        if(inst instanceof GotoInstruction gotoInst) {
            return 0; // Goto does not change the stack
        }
        return 0;
    }

    private String generateMethod(Method method) {
        //System.out.println("STARTING METHOD " + method.getMethodName());
        // set method
        System.out.println("Generating method: " + method.getMethodName());
        currentMethod = method;

        var code = new StringBuilder();

        // calculate modifier
        var modifier = types.getModifier(method.getMethodAccessModifier());

        var methodName = method.getMethodName();
        if(methodName.equals("main")){
            modifier = "public static ";
        }

        // String staticCode = method.isStaticMethod() ? "static " : "";
        var params = new StringBuilder();
        var returnType = types.getJasminDescriptor(method.getReturnType());

        for (var param : method.getParams()) {
            if(param.getType() instanceof ArrayType){
                if(methodName.equals("main")&&param.equals(method.getParams().get(0))){
                    params.append("[Ljava/lang/String;");
                    continue;
                }
                params.append("[");
                var elementType = ((ArrayType)param.getType()).getElementType();
                params.append(types.getJasminDescriptor(elementType));
            }else if(param instanceof ArrayOperand arrayOperand){
                params.append("[");
                var elementType = ((ArrayOperand)param).getType();
                if(elementType instanceof ArrayType) {
                    elementType = ((ArrayType) elementType).getElementType();
                }
                params.append(types.getJasminDescriptor(elementType));
            }else{
                params.append(types.getJasminDescriptor(param.getType()));
            }
        }


        code.append("\n.method ").append(modifier)
                .append(methodName)
                .append("(" + params + ")" + returnType).append(NL);

        var stackSize = MaxStacks.getOrDefault(methodName, 5);
        var localsSize = MaxLocals.getOrDefault(methodName, 99);
        // Add limits
        code.append(TAB).append(".limit stack ").append(stackSize).append(NL);
        code.append(TAB).append(".limit locals ").append(localsSize).append(NL);

        for (var inst : method.getInstructions()) {
            var instCode = StringLines.getLines(apply(inst)).stream()
                    .collect(Collectors.joining(NL + TAB, TAB, NL));

            var label = method.getLabels(inst);
            var labelCode = "";
            if (!label.isEmpty()) {
                 labelCode = label.getFirst() + ":" + NL;
                code.append(labelCode);
            }
            code.append(instCode);
        }

        code.append(".end method\n");

        // unset method
        currentMethod = null;
        //System.out.println("ENDING METHOD " + method.getMethodName());
        return code.toString();
    }

    /*private String generateInvokeStatic(InvokeStaticInstruction invokeStatic) {
        var code = new StringBuilder();
        var caller = invokeStatic.getCaller();
        var methodName = invokeStatic.getMethodName();
        if (!(caller instanceof Operand operand)) {
            throw new NotImplementedException("Caller is not an Operand: " + caller.getClass());
        }
        if (!(methodName instanceof LiteralElement literal)) {
            throw new NotImplementedException("Method name is not a LiteralElement: " + methodName.getClass());
        }
        var className = operand.getName();
        var methodNameStr = literal.getLiteral();

        invokeStatic.getArguments().forEach(param -> code.append(apply(param)));

        var params = new StringBuilder();
        for (var param: invokeStatic.getArguments()) {
            params.append(types.getJasminDescriptor(param.getType()));
        }

        code.append("invokestatic ").append(className);
        code.append("/").append(methodNameStr);
        code.append("(").append(params).append(")");
        code.append(types.getJasminDescriptor(invokeStatic.getReturnType())).append(NL);

        return code.toString();
    }
    */

    private String generateAssign(AssignInstruction assign) {
        StringBuilder result = new StringBuilder();
        // Get the destination operand
        Element dest = assign.getDest();
        // Get the right-hand side instruction
        Instruction rhs = assign.getRhs();

        if (dest instanceof ArrayOperand arrayDest){
            String arrayName = arrayDest.getName();
            var varInfo = currentMethod.getVarTable().get(arrayName);
            if (varInfo == null) {
                result.append("aload_1").append(NL);
            }else{
                int virtualReg = varInfo.getVirtualReg();
                result.append(types.getLoadInstruction(arrayDest.getType(), virtualReg, true)).append(NL);
            }

            result.append(apply(arrayDest.getIndexOperands().get(0)));
            result.append(apply(rhs));

            Type arrayType = arrayDest.getType();
            if(arrayType instanceof ArrayType temp){
                arrayType = temp.getElementType();
            }

            result.append(types.getArrayStorePrefix(arrayType)).append(NL);
            return result.toString();
        }

        if (dest instanceof Operand operand && rhs instanceof BinaryOpInstruction binaryOp) {
            OperationType opType = binaryOp.getOperation().getOpType();
            if (opType == OperationType.ADD) {
                Element left = binaryOp.getLeftOperand();
                Element right = binaryOp.getRightOperand();

                if (left instanceof Operand lOp && right instanceof LiteralElement rLit
                        && lOp.getName().equals(operand.getName()) && isSmallConstant(rLit)) {
                    System.out.println(">> Using iinc");
                    int reg = currentMethod.getVarTable().get(operand.getName()).getVirtualReg();
                    result.append("iinc ").append(reg).append(" ").append(rLit.getLiteral()).append(NL);
                    return result.toString();
                }

                if (right instanceof Operand rOp && left instanceof LiteralElement lLit
                        && rOp.getName().equals(operand.getName()) && isSmallConstant(lLit)) {
                    int reg = currentMethod.getVarTable().get(operand.getName()).getVirtualReg();
                    result.append("iinc ").append(reg).append(" ").append(lLit.getLiteral()).append(NL);
                    return result.toString();
                }
            }
        }


        // Otimização extra para padrão: tmp := i + 1; i := tmp
        if (rhs instanceof SingleOpInstruction rhsSingleOp && rhsSingleOp.getSingleOperand() instanceof Operand rhsOp) {
            var varEntry = currentMethod.getVarTable().get(rhsOp.getName());
            if (varEntry != null) {
                Instruction defInstr = null;
                for (Instruction inst : currentMethod.getInstructions()) {
                    if (inst instanceof AssignInstruction tmpAssign
                            && tmpAssign.getDest() instanceof Operand tmpOp
                            && tmpOp.getName().equals(rhsOp.getName())) {
                        defInstr = tmpAssign;
                        break;
                    }
                }

                if (defInstr instanceof AssignInstruction tmpAssign
                        && tmpAssign.getRhs() instanceof BinaryOpInstruction binOp
                        && tmpAssign.getDest() instanceof Operand tmpDest
                        && tmpDest.getName().equals(rhsOp.getName())
                        && dest instanceof Operand finalDest) {

                    Element left = binOp.getLeftOperand();
                    Element right = binOp.getRightOperand();
                    OperationType opType = binOp.getOperation().getOpType();

                    if (opType == OperationType.ADD &&
                            ((left instanceof Operand lOp && lOp.getName().equals(finalDest.getName()) && right instanceof LiteralElement rLit && isSmallConstant(rLit))
                                    || (right instanceof Operand rOp && rOp.getName().equals(finalDest.getName()) && left instanceof LiteralElement lLit && isSmallConstant(lLit)))) {
                        int reg = currentMethod.getVarTable().get(finalDest.getName()).getVirtualReg();
                        String increment = (left instanceof LiteralElement) ? ((LiteralElement) left).getLiteral() : ((LiteralElement) right).getLiteral();
                        return "iinc " + reg + " " + increment + NL;
                    }
                }
            }
        }



        //Default
        result.append(apply(rhs));

        if(!(dest instanceof Operand operand)){
            throw new NotImplementedException("Destination type is not valid: " + dest.getClass());
        }

        Type destType = operand.getType();
        int reg;
        var varDesc = currentMethod.getVarTable().get(operand.getName());

        if (varDesc == null) {
            int index = findParamIndex(operand);
            int offset = currentMethod.getMethodName().equals("main") ? 0 : 1;
            reg = index + offset;
        } else {
            reg = varDesc.getVirtualReg();
        }

        if (destType instanceof ArrayType) {
            result.append("astore ").append(reg).append(NL);
        } else {
            result.append(types.getStoreInstruction(destType, reg)).append(NL);
        }

        return result.toString();
    }

    private String generateSingleOp(SingleOpInstruction singleOp) {
        return apply(singleOp.getSingleOperand());
    }

    private String generateSingleOpCond(SingleOpCondInstruction singleOp){
        var code = new StringBuilder();
        var op = singleOp.getOperands().getFirst();
        code.append(apply(op));
        code.append("ifne ");
        code.append(singleOp.getLabel());
        return code.toString();
    }

    private String generateGoto(GotoInstruction gotoInst) {
        return "goto " + gotoInst.getLabel() + NL;
    }

    private String generateLiteral(LiteralElement literal) {
        int value = Integer.parseInt(literal.getLiteral());
        return loadConstant(value);
    }

    private String generateOperand(Operand operand) {
        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());
        var typePrefix = operand.getType();


        if(reg == null) {
            if(typePrefix instanceof ArrayType){
                return "aload_1"+ NL;
            }else{
                return "aload_1" + NL;
            }
        }

        int virtualReg = reg.getVirtualReg();
        // TODO: Hardcoded for int type, needs to be expanded
        return types.getLoadInstruction(typePrefix, virtualReg, false) + NL;
    }

    private String generateBinaryOp(BinaryOpInstruction binaryOp) {
        var code = new StringBuilder();

        // load values on the left and on the right
        code.append(apply(binaryOp.getLeftOperand()));
        code.append(apply(binaryOp.getRightOperand()));

        var typePrefix = types.getJasminType(binaryOp.getLeftOperand().getType());

        // apply operation
        var op = switch (binaryOp.getOperation().getOpType()) {
            case ADD -> typePrefix + "add";
            case MUL -> typePrefix + "mul";
            case SUB -> typePrefix + "sub";
            case DIV -> typePrefix + "div";
            case LTH -> {
                String trueLabel = "cmpTrue" + types.getCurrentTemp();
                String endLabel = "cmpEnd" + types.getCurrentTemp();

                boolean rightIsZero = binaryOp.getRightOperand() instanceof LiteralElement lit && lit.getLiteral().equals("0");
                boolean leftIsZero = binaryOp.getLeftOperand() instanceof LiteralElement lit && lit.getLiteral().equals("0");

                if (rightIsZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    yield "iflt " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                } else if (leftIsZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    yield "ifgt " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    yield "if_icmplt " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                }
            }
            case GTH -> {
                String trueLabel = "cmpTrue" + types.getCurrentTemp();
                String endLabel = "cmpEnd" + types.getCurrentTemp();
                yield "if_icmpgt " + trueLabel + NL +
                        "iconst_0" + NL +
                        "goto " + endLabel + NL +
                        trueLabel + ":" + NL +
                        "iconst_1" + NL +
                        endLabel + ":" + NL;
            }
            case EQ -> {
                String trueLabel = "cmpTrue" + types.getCurrentTemp();
                String endLabel = "cmpEnd" + types.getCurrentTemp();
                yield "if_icmpeq " + trueLabel + NL +
                        "iconst_0" + NL +
                        "goto " + endLabel + NL +
                        trueLabel + ":" + NL +
                        "iconst_1" + NL +
                        endLabel + ":" + NL;
            }
            case NEQ -> {
                String trueLabel = "cmpTrue" + types.getCurrentTemp();
                String endLabel = "cmpEnd" + types.getCurrentTemp();
                yield "if_icmpne " + trueLabel + NL +
                        "iconst_0" + NL +
                        "goto " + endLabel + NL +
                        trueLabel + ":" + NL +
                        "iconst_1" + NL +
                        endLabel + ":" + NL;
            }
            case GTE -> {
                String trueLabel = "cmpTrue" + types.getCurrentTemp();
                String endLabel = "cmpEnd" + types.getCurrentTemp();

                boolean rightIsZero = binaryOp.getRightOperand() instanceof LiteralElement lit && lit.getLiteral().equals("0");
                boolean leftIsZero = binaryOp.getLeftOperand() instanceof LiteralElement lit && lit.getLiteral().equals("0");

                if (rightIsZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    yield "ifge " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                } else if (leftIsZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    yield "ifle " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    yield "if_icmpge " + trueLabel + NL +
                            "iconst_0" + NL +
                            "goto " + endLabel + NL +
                            trueLabel + ":" + NL +
                            "iconst_1" + NL +
                            endLabel + ":" + NL;
                }
            }
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        code.append(op).append(NL);

        return code.toString();
    }

    private String generateNew(NewInstruction newInst) {
        var code = new StringBuilder();
        Type returnType = newInst.getReturnType();

        if (returnType instanceof ArrayType arrayType) {
            // Assumindo que o primeiro operando representa o tamanho
            if (!newInst.getOperands().isEmpty()) {
                code.append(apply(newInst.getOperands().get(0)));
            }
            code.append("newarray ").append(getJasminPrimitiveArrayType(arrayType.getElementType())).append(NL);

            return code.toString();
        }

        // Criação de objetos
        if (newInst.getCaller() instanceof Operand operand) {
            code.append("new ").append(operand.getName()).append(NL);
        }

        return code.toString();
    }

    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();

        if (returnInst.getReturnType().toString().equals("VOID")){
            return "return";
        }

        if (returnInst.getOperand().isPresent()) {
            Element element = returnInst.getOperand().get();
            if (element instanceof TreeNode treeNode) {
                code.append(apply(treeNode));
            } else {
                throw new NotImplementedException("Operand is not a TreeNode: " + element.getClass());
            }
        }

        var returnType = currentMethod.getReturnType();
        var typePrefix = types.getJasminType(returnType);

        code.append(typePrefix).append("return").append(NL);

        return code.toString();
    }

    private String generatePutField(PutFieldInstruction putFieldInstruction) {
        StringBuilder code = new StringBuilder();

        // Obter os operandos relevantes
        List<Element> operands = putFieldInstruction.getOperands();
        Element object = operands.get(0); // O objeto no qual o campo será colocado
        Element fieldValue = operands.get(1); // O valor a ser colocado no campo
        Element value = operands.get(2); // O valor do campo

        // Gerar código para carregar o objeto
        code.append(apply(object));
        code.append(apply(value));

        // Obter o nome do campo e o tipo
        String owner = ollirResult.getOllirClass().getClassName();
        String name = ((Operand) fieldValue).getName();
        var descriptor = types.getJasminDescriptor(putFieldInstruction.getFieldType());

        // Gerar a instrução putfield
        code.append("putfield ").append(owner).append("/").append(name).append(" ").append(descriptor).append(NL);

        return code.toString();
    }

    private String generateGetField(GetFieldInstruction getFieldInstruction) {
        StringBuilder builder = new StringBuilder();

        // Obter os operandos relevantes
        List<Element> operands = getFieldInstruction.getOperands();
        Element instanceRef = operands.get(0); // A instância do objeto
        Element field = operands.get(1); // O campo a ser obtido

        // Gerar código para carregar a instância do objeto
        builder.append(apply(instanceRef));

        // Obter o nome do campo e o tipo
        String owner = ollirResult.getOllirClass().getClassName();
        String name = ((Operand) field).getName();
        var descriptor = types.getJasminDescriptor(getFieldInstruction.getFieldType());

        // Gerar a instrução getfield
        builder.append("getfield ").append(owner).append("/").append(name).append(" ").append(descriptor).append(NL);

        return builder.toString();
    }


    private String generateCall(CallInstruction call) {
        if(call instanceof InvokeVirtualInstruction invokeVirtualInstruction){
            return generateVirtualCall((InvokeVirtualInstruction) call);
        }else if(call instanceof InvokeSpecialInstruction invokeSpecialInstruction){
            return generateSpecialCall((InvokeSpecialInstruction) call);
        }else if(call instanceof InvokeStaticInstruction invokeStaticInstruction){
            return generateStaticCall((InvokeStaticInstruction) call);
        }else if(call instanceof NewInstruction newInstruction){
            return generateNewCall((NewInstruction) call);
        }else {
            throw new NotImplementedException("Call type not supported: " + call.getClass().getName());
        }
    }

    private void appendArguments(CallInstruction call, StringBuilder code) {
        for (int i = 2; i < call.getOperands().size(); i++) {
            code.append(apply(call.getOperands().get(i)));
        }
    }

    private String getClassName(Element caller) {
        if (caller instanceof Operand operand && operand.getType() instanceof ClassType classType) {
            String name = classType.getName();
            return name.equals("this") ? ollirResult.getOllirClass().getClassName() : name;
        }
        return ollirResult.getOllirClass().getClassName();
    }

    private String getMethodName(Element methodNameElem) {
        return (methodNameElem instanceof LiteralElement le) ? le.getLiteral() : "toString";
    }

    private String getParameterTypeDescriptor(Element arg){
        return types.getJasminDescriptor(arg.getType()).toString();
    }

    private String buildParamsDescriptor(CallInstruction call, int startIndex) {
        StringBuilder params = new StringBuilder();
        for (int i = startIndex; i < call.getOperands().size(); i++) {
            params.append(getParameterTypeDescriptor(call.getOperands().get(i)));
        }
        return params.toString();
    }

    private String generateVirtualCall(InvokeVirtualInstruction call) {
        StringBuilder code = new StringBuilder();

        Element caller = call.getOperands().get(0);
        code.append(apply(caller));
        appendArguments(call, code);

        String className = getClassName(caller);
        String methodName = getMethodName(call.getOperands().get(1));
        String descriptor = buildParamsDescriptor(call, 2);
        var returnType = types.getJasminDescriptor(call.getReturnType());

        code.append("invokevirtual ").append(className).append("/").append(methodName)
                .append("(").append(descriptor).append(")").append(returnType).append(NL);
        return code.toString();
    }

    private String generateSpecialCall(InvokeSpecialInstruction call) {
        StringBuilder code = new StringBuilder();

        Element caller = call.getOperands().get(0);
        code.append(apply(caller));
        appendArguments(call, code);

        String className = call.getSuperClass().orElse(getClassName(caller));
        String methodName = getMethodName(call.getOperands().get(1));
        String descriptor = buildParamsDescriptor(call, 2);
        var returnType = types.getJasminDescriptor(call.getReturnType());

        code.append("invokespecial ").append(className).append("/").append(methodName)
                .append("(").append(descriptor).append(")").append(returnType).append(NL);
        return code.toString();
    }

    private String generateStaticCall(InvokeStaticInstruction call) {
        StringBuilder code = new StringBuilder();

        appendArguments(call, code);

        String className = (call.getOperands().get(0) instanceof Operand operand) ? operand.getName() : ollirResult.getOllirClass().getClassName();
        String methodName = getMethodName(call.getOperands().get(1));
        String descriptor = buildParamsDescriptor(call, 2);
        var returnType = types.getJasminDescriptor(call.getReturnType());

        code.append("invokestatic ").append(className).append("/").append(methodName)
                .append("(").append(descriptor).append(")").append(returnType).append(NL);
        return code.toString();
    }

    private String generateNewCall(NewInstruction call) {
        StringBuilder code = new StringBuilder();

        Type type = call.getReturnType();

        if(type instanceof ClassType classType){
            // If the type is a class, we need to create a new instance
            code.append("new ").append(classType.getName().replace(".", "/")).append(NL);
            code.append("dup").append(NL);
        } else if(type instanceof ArrayType arrayType) {
            // If the type is an array, we need to create a new array
            if (!call.getOperands().isEmpty()) {
                code.append(apply(call.getOperands().get(0))).append("newarray int").append(NL);
            }
        }
        return code.toString();
    }



    //FUNÇÔES AUXILIARES
    private boolean isIincPattern(Operand lhs, Element left, Element right){
        if(left instanceof Operand lOp && right instanceof LiteralElement rLit){
            return lOp.getName().equals(lhs.getName()) && rLit.getLiteral().equals("1");
        }
        if( left instanceof LiteralElement lLit && right instanceof Operand rOp){
            return rOp.getName().equals(lhs.getName()) && lLit.getLiteral().equals("1");
        }
        return false;
    }

    private boolean isSmallConstant(LiteralElement literal) {
        try {
            int value = Integer.parseInt(literal.getLiteral());
            return value >= -128 && value <= 127;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private int extractIncrement(LiteralElement literal) {
        return Integer.parseInt(literal.getLiteral());
    }

    private String loadConstant(int value) {
        if(value>=-1 && value<=5) {
            return "iconst_" + (value == -1 ? "m1" : value) + NL;
        }
        if(value>=-128 && value<=127) {
            return "bipush " + value + NL;
        }
        if(value>=-32768 && value<=32767) {
            return "sipush " + value + NL;
        }
        return "ldc " + value + NL; // For larger constants, use ldc
    }

    private int findParamIndex(Operand operand) {
        for(int i=0; i<currentMethod.getParams().size(); i++){
            if(currentMethod.getParams().get(i) instanceof Operand param && param.getName().equals(operand.getName())){
                return i;
            }
        }
        return -1;
    }

    private String storeToRegister(Type type, int reg) {
        if(reg>=0 && reg<=3) {
            if(type instanceof BuiltinType builtinType) {
                 return switch (builtinType.getKind()) {
                    case INT32, BOOLEAN -> "istore_" + reg + NL;
                    default -> "astore_" + reg + NL;
                };
            }
            return "astore_" + reg + NL;
        }
        return types.getStoreInstruction(type, reg) + NL;
    }

    private String generateOpCond(OpCondInstruction opCond) {
        var condition = opCond.getCondition();
        var targetLabel = opCond.getLabel();

        if (condition instanceof BinaryOpInstruction binary) {
            Element left = binary.getLeftOperand();
            Element right = binary.getRightOperand();
            OperationType opType = binary.getOperation().getOpType();

            boolean leftIsZero = right instanceof LiteralElement lit && lit.getLiteral().equals("0");
            boolean rightIsZero = left instanceof LiteralElement lit && lit.getLiteral().equals("0");

            StringBuilder code = new StringBuilder();

            if (leftIsZero || rightIsZero) {
                Element nonZero = leftIsZero ? left : right;
                code.append(apply(nonZero));

                boolean isLeftZero = leftIsZero;

                String jump = switch (opType) {
                    case LTH -> isLeftZero ? "ifgt" : "iflt";
                    case GTH -> isLeftZero ? "iflt" : "ifgt";
                    case EQ  -> "ifeq";
                    case NEQ -> "ifne";
                    case GTE -> isLeftZero ? "ifle" : "ifge";
                    case LTE -> isLeftZero ? "ifge" : "ifle";
                    default -> throw new NotImplementedException("OpCondInstruction with binary op " + opType);
                };

                code.append(jump).append(" ").append(targetLabel).append(NL);
                return code.toString();
            }

            // Fallback: full comparison
            code.append(apply(left));
            code.append(apply(right));

            String jump = switch (opType) {
                case LTH -> "if_icmplt";
                case GTH -> "if_icmpgt";
                case EQ  -> "if_icmpeq";
                case NEQ -> "if_icmpne";
                case GTE -> "if_icmpge";
                case LTE -> "if_icmple";
                default -> throw new NotImplementedException("OpCondInstruction with binary op " + opType);
            };

            code.append(jump).append(" ").append(targetLabel).append(NL);
            return code.toString();
        }

        if (condition instanceof UnaryOpInstruction unary) {
            // Assume NOTB (logical not), jump if value == 0
            StringBuilder code = new StringBuilder();
            code.append(apply(unary.getOperands().get(0)));
            code.append("ifeq ").append(targetLabel).append(NL);
            return code.toString();
        }

        throw new NotImplementedException("Unsupported condition in OpCondInstruction: " + condition.getClass());
    }

    private String generateUnaryOp(UnaryOpInstruction instruction) {
            StringBuilder builder = new StringBuilder();
            Element operand = instruction.getOperands().get(0);
            OperationType operation = instruction.getOperation().getOpType();

            builder.append(apply(operand));

            if (operation == OperationType.NOTB) {
                String labelTrue = "labelTrue_" + types.getCurrentTemp();
                String labelExit = "labelExit_" + types.getCurrentTemp();

                builder.append("ifeq ").append(labelTrue).append(NL);
                builder.append("iconst_0").append(NL);
                builder.append("goto ").append(labelExit).append(NL);
                builder.append(labelTrue).append(":").append(NL);
                builder.append("iconst_1").append(NL);
                builder.append(labelExit).append(":").append(NL);
            } else {
                throw new NotImplementedException("Unary operation not supported: " + operation);
            }

            return builder.toString();
    }

    private String generateArrayLenght(ArrayLengthInstruction instr) {
        StringBuilder builder = new StringBuilder();

        // Obter referência ao array a partir dos operandos
        Element array = instr.getOperands().getFirst();

        // Gerar o código para carregar o array na stack
        builder.append(apply(array));

        // Instrução Jasmin que obtém o tamanho do array
        builder.append("arraylength").append(NL);

        return builder.toString();
    }

    private String getJasminPrimitiveArrayType(Type type) {
        if (!(type instanceof BuiltinType builtin)) {
            throw new RuntimeException("Only builtin types supported for newarray");
        }

        return switch (builtin.getKind()) {
            case INT32 -> "int";
            case BOOLEAN -> "boolean";
            default -> throw new RuntimeException("Unsupported primitive type for newarray: " + builtin.getKind());
        };
    }
}