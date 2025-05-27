package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.ArrayList;
import java.util.List;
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
        var fullSuperClass = "java/lang/Object";

        code.append(".super ").append(fullSuperClass).append(NL);

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {

            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            // previously
            if (method.isConstructMethod()) {
                continue;
            }

            code.append(apply(method));
        }

        return code.toString();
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
        var typePrefix = types.getJasminType(operand.getType());

        // TODO: Hardcoded for int type, needs to be expanded
        return typePrefix + "load " + reg.getVirtualReg() + NL;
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