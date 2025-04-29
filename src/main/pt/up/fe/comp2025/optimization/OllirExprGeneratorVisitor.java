package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;

import java.lang.reflect.Array;
import java.util.ArrayList;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends PreorderJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    public OllirExprGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
    }


    @Override
    protected void buildVisitor() {
        addVisit(VAR_REF_EXPR, this::visitVarRef);
        addVisit(BINARY_OP, this::visitBinExpr);
        addVisit(INTEGER, this::visitInteger);
        addVisit(BOOLEAN_ID, this::visitBoolean);
        addVisit(IMPORTED_METHOD_CALL, this::visitImportedMethodCall);

        // Add default visitor for any nodes we don't explicitly handle
        setDefaultVisit(this::defaultVisit);
    }

    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        System.out.println("oi");
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        String value = node.hasAttribute("value") ? node.get("value") : "0"; // Default to 0 if no value provided
        String code = value + ollirIntType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        System.out.println("oi2");
        var boolType = TypeUtils.newBooleanType();
        String ollirBoolType = ollirTypes.toOllirType(boolType);
        String value = node.get("value").equals("true") ? "1" : "0"; // true -> 1, false -> 0 in OLLIR
        String code = value + ollirBoolType;
        return new OllirExprResult(code);
    }

    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {
        System.out.println("oi3");
        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        computation.append(lhs.getComputation());
        computation.append(rhs.getComputation());

        String operator = node.get("op");

        // Handle logical operators && and ||
        if (operator.equals("&&") || operator.equals("||")) {
            String ollirBoolType = OptUtils.toOllirType(TypeUtils.newBooleanType());
            String resultCode = ollirTypes.nextTemp() + ollirBoolType;

            // Default to 0 (false)
            computation.append(resultCode).append(SPACE)
                    .append(ASSIGN).append(ollirBoolType).append(SPACE)
                    .append("0").append(END_STMT);

            if (operator.equals("&&")) {
                // iand (bitwise AND), result will be 1 only if both lhs and rhs are 1
                String labelThen = ollirTypes.nextTemp();
                String labelEnd = ollirTypes.nextTemp();

                // Check lhs: if it's false, skip rhs (jump to labelEnd)
                computation.append("if_icmpeq").append(SPACE)
                        .append(lhs.getCode()).append(SPACE)
                        .append("0").append(SPACE)
                        .append(labelEnd).append(END_STMT);

                // If lhs is true, check rhs
                computation.append(labelThen).append(":").append(END_STMT);
                computation.append(resultCode).append(SPACE)
                        .append(ASSIGN).append(ollirBoolType).append(SPACE)
                        .append(lhs.getCode()).append(SPACE)
                        .append("iand").append(SPACE)
                        .append(rhs.getCode()).append(END_STMT);
                computation.append(labelEnd).append(":").append(END_STMT);

            } else if (operator.equals("||")) {
                // ior (bitwise OR), result will be 1 if either lhs or rhs is 1
                String labelThen = ollirTypes.nextTemp();
                String labelEnd = ollirTypes.nextTemp();

                // Check lhs: if it's true, no need to check rhs (jump to labelEnd)
                computation.append("if_icmpeq").append(SPACE)
                        .append(lhs.getCode()).append(SPACE)
                        .append("1").append(SPACE)
                        .append(labelThen).append(END_STMT);

                // If lhs is false, check rhs
                computation.append(labelThen).append(":").append(END_STMT);
                computation.append(resultCode).append(SPACE)
                        .append(ASSIGN).append(ollirBoolType).append(SPACE)
                        .append(lhs.getCode()).append(SPACE)
                        .append("ior").append(SPACE)
                        .append(rhs.getCode()).append(END_STMT);
                computation.append(labelEnd).append(":").append(END_STMT);
            }

            return new OllirExprResult(resultCode, computation);
        }

        String resOllirType = OptUtils.toOllirType(types.getExprType(node));
        String code = ollirTypes.nextTemp() + resOllirType;

        computation.append(code).append(SPACE)
                .append(ASSIGN).append(resOllirType).append(SPACE)
                .append(lhs.getCode()).append(SPACE)
                .append(operator).append(OptUtils.toOllirType(types.getExprType(node))).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        return new OllirExprResult(code, computation);
    }



    private OllirExprResult visitVarRef(JmmNode node, Void unused) {
        System.out.println("oi86761");

        var id = node.get("name");
        Type type = types.getExprType(node);
        String ollirType = ollirTypes.toOllirType(type);

        String code = id + ollirType;

        return new OllirExprResult(code);
    }

    private OllirExprResult visitImportedMethodCall(JmmNode node, Void unused) {
        System.out.println("oi4");
        return new OllirExprResult("");
    }

    /**
     * Default visitor. Visits every child node and return an empty result.
     *
     * @param node
     * @param unused
     * @return
     */
    private OllirExprResult defaultVisit(JmmNode node, Void unused) {
        System.out.println(node);
        return OllirExprResult.EMPTY;
    }

}
