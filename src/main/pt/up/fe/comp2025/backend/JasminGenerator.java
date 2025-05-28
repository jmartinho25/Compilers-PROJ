package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import org.specs.comp.ollir.type.BuiltinKind;
import org.specs.comp.ollir.type.BuiltinType;
import org.specs.comp.ollir.type.Type;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import javax.lang.model.type.ArrayType;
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

    private Map<String,Integer> methodMaxLocals=new HashMap<>();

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


    private String generateClassUnit(ClassUnit classUnit) {

        var code = new StringBuilder();

        // generate class name
        var className = ollirResult.getOllirClass().getClassName();
        code.append(".class ").append(className).append(NL).append(NL);

        // TODO: When you support 'extends', this must be updated
        var superClass=classUnit.getSuperClass();
        String fullSuperClass;
        if(superClass != null) {
            fullSuperClass=superClass;
        }else{
            fullSuperClass = "java/lang/Object"; // Default super class
        }

        code.append(".super ").append(fullSuperClass).append(NL).append(NL);

        for(Field field : classUnit.getFields()){
            code.append(".field ")
                    .append(types.getModifier(field.getFieldAccessModifier()))
                    .append(field.getFieldName()).append(" ")
                    .append(types.getJasminType(field.getFieldType())).append(NL);
        }
        if(!classUnit.getFields().isEmpty()) code.append(NL);

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor).append(NL);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {

            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            // previously
            if (method.isConstructMethod()) {
                continue;
            }
            calculateMethodLimits(method);
            code.append(apply(method));
        }

        return code.toString();
    }

    private void calculateMethodLimits(Method method) {
        int maxLocals=method.getParams().size()+1;
        for(var entry : method.getVarTable().entrySet()) {
            var reg = entry.getValue();
            int virtualReg = reg.getVirtualReg();
            maxLocals = Math.max(maxLocals, virtualReg+1);
        }
        methodMaxLocals.put(method.getMethodName(),maxLocals);
    }

    private int calculateMaxStackSize(Method method) {
        int maxStackSize = 0;
        int currentStackSize=0;

        for(var inst : method.getInstructions()) {
            int stackChange = getStackChange(inst);
            currentStackSize += stackChange;
            maxStackSize = Math.max(maxStackSize, currentStackSize);

            if(currentStackSize<0) currentStackSize=0;
        }

        int minStackSize = calculateMinStackSize(method);
        return Math.max(maxStackSize, minStackSize);// At least one value on the stack for the return value
    }

    private int calculateMinStackSize(Method method) {
        int minStackSize=1; //Basic operations

        for(var inst : method.getInstructions()) {
            if(inst instanceof CallInstruction call) {
                int argsSize = call.getOperands().size() -2;
                if(call instanceof InvokeVirtualInstruction ||call instanceof InvokeSpecialInstruction) {
                    minStackSize += Math.max(minStackSize, 3+argsSize);
                }else if(call instanceof InvokeStaticInstruction) {
                    minStackSize += Math.max(minStackSize, 2 + argsSize);
                }else if(call instanceof NewInstruction) {
                    minStackSize += Math.max(minStackSize, 3);
                }
            }else if (inst instanceof BinaryOpInstruction binaryOp) {
                minStackSize =Math.max(minStackSize, 3);
            }else if(inst instanceof AssignInstruction assign) {
                if(assign.getDest() instanceof ArrayOperand) {
                    minStackSize = Math.max(minStackSize, 4);
                }
            }

        }
        return minStackSize;
    }


    private int getStackChange(Instruction inst) {
        if(inst instanceof AssignInstruction assign) {
            Element lhs=assign.getDest();
            Instruction rhs=assign.getRhs();
            if(lhs instanceof Operand) {
                return getStackChange(rhs);
            }else{
                return getStackChange(rhs)- 1;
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
        String staticCode = method.isStaticMethod() ? "static " : "";
        var params = new StringBuilder();
        var returnType = types.getJasminDescriptor(method.getReturnType());

        for (var param : method.getParams()) {
            params.append(types.getJasminDescriptor(param.getType()));
        }


        code.append("\n.method ").append(modifier).append(staticCode)
                .append(methodName)
                .append("(" + params + ")" + returnType).append(NL);

        // Add limits
        code.append(TAB).append(".limit stack 99").append(NL);
        code.append(TAB).append(".limit locals 99").append(NL);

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

        if ("INT32[]".equals(newInst.getCaller().getType().toString())) {
            newInst.getArguments().forEach(arg -> code.append(apply(arg)));
            code.append("newarray int").append(NL);
            return code.toString();
        }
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
}