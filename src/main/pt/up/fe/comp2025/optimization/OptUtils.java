package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.collections.AccumulatorMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import static pt.up.fe.comp2025.ast.Kind.TYPE;

/**
 * Utility methods related to the optimization middle-end.
 */
public class OptUtils {


    private final AccumulatorMap<String> temporaries;
    private final AccumulatorMap<String> labels; // Para armazenar diferentes tipos de labels

    private final TypeUtils types;

    public OptUtils(TypeUtils types) {
        this.types = types;
        this.temporaries = new AccumulatorMap<>();
        this.labels = new AccumulatorMap<>();
    }


    public String nextTemp() {
        return nextTemp("tmp");
    }

    public String nextTemp(String prefix) {
        // Subtract 1 because the base is 1
        var nextTempNum = temporaries.add(prefix) - 1;
        return prefix + nextTempNum;
    }
    
    // Métodos para gerar labels para controle de fluxo no OLLIR
    public String nextIfLabel() {
        return "if_" + labels.add("if");
    }
    
    public String nextEndLabel() {
        return "end_" + labels.add("end");
    }
    
    public String nextBodyLabel() {
        return "body_" + labels.add("body");
    }
    
    public String nextCondLabel() {
        return "cond_" + labels.add("cond");
    }


    public static String toOllirType(JmmNode typeNode) {

        TYPE.checkOrThrow(typeNode);

        if (typeNode.getKind().equals("VoidType")) {
            return ".V";
        }


        String typeName = toOllirType(typeNode.get("name"));
        if (typeNode.get("isArray").equals("true")) {
            typeName = ".array" + typeName;
        }

        return typeName;
    }

    public static String toOllirType(Type type) {
        if(type.isArray()) {
            return ".array"+toOllirType(type.getName());
        }
        return toOllirType(type.getName());
    }

    private static String toOllirType(String typeName) {

        String type = "." + switch (typeName) {
            case "int" -> "i32";
            case "boolean" -> "bool";
            case "String" -> "String";
            case "void" -> "V";
            default->typeName;
        };

        return type;
    }


}
