package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import org.specs.comp.ollir.type.BuiltinKind;
import org.specs.comp.ollir.type.BuiltinType;
import org.specs.comp.ollir.type.Type;
import org.specs.comp.ollir.type.ArrayType;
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
        generators.put(InvokeStaticInstruction.class, this::generateInvokeStatic);
        generators.put(PutFieldInstruction.class, this::generatePutField);
        generators.put(GetFieldInstruction.class, this::generateGetField);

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
                params.append(types.getJasminType(elementType));
            }else{
                params.append(types.getJasminType(param.getType()));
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

    private String generateInvokeStatic(InvokeStaticInstruction invokeStatic) {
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

    private String generateAssign(AssignInstruction assign) {
        var code = new StringBuilder();

        // generate code for loading what's on the right
        code.append(apply(assign.getRhs()));

        // store value in the stack in destination
        var lhs = assign.getDest();

        if (!(lhs instanceof Operand operand)) {
            throw new NotImplementedException(lhs.getClass());
        }

        var reg = currentMethod.getVarTable().get(operand.getName());
        var typePrefix = types.getJasminType(operand.getType());

        code.append(typePrefix).append("store ").append(reg.getVirtualReg()).append(NL);

        return code.toString();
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
        return "ldc " + literal.getLiteral() + NL;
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
            case LTH -> {
                var bodyLabel = "lthBody" + types.getCurrentTemp();
                var endLabel = "lthEnd" + types.getCurrentTemp();
                yield "if_icmplt " + bodyLabel + NL + "ldc 0" + NL + "goto " + endLabel + NL + bodyLabel + ":" + NL + "ldc 1" + NL + endLabel + ":";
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
            code.append("newarray ").append(types.getJasminType(arrayType.getElementType())).append(NL);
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

}