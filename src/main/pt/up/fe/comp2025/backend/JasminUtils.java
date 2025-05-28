package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.type.*;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.HashMap;
import java.util.Map;

public class JasminUtils {

    private final OllirResult ollirResult;

    private int currentTemp;

    public JasminUtils(OllirResult ollirResult) {
        // Can be useful to have if you expand this class with more methods
        this.ollirResult = ollirResult;
        this.currentTemp = 0;
    }


    public String getModifier(AccessModifier accessModifier) {
        return accessModifier != AccessModifier.DEFAULT ?
                accessModifier.name().toLowerCase() + " " :
                "";
    }

    public int getCurrentTemp() {
        int temp = currentTemp;
        currentTemp++;
        return temp;
    }

    public Object getJasminDescriptor (Type type){
        if (type instanceof ClassType) {
            ClassType classType = (ClassType) type;
            return classType.getName();
        } else if (type instanceof ArrayType) {
            if (type.toString().equals("STRING[]")) {
                return "[Ljava/lang/String;";
            }
            return "[I";
        }  else if( type instanceof BuiltinType) {
                    switch (type.toString()){
                        case "INT32":
                            return "I";
                        case "BOOLEAN":
                            return "Z";
                        case "VOID":
                            return "V";
                        default:
                            throw new NotImplementedException("Type not implemented: " + type);
                    }
                };


        return null;
    }

    public String getJasminType(Type type) {
        if (type instanceof ClassType) {
            ClassType classType = (ClassType) type;
            return classType.getName();
        } else if (type instanceof ArrayType) {
            if (type.toString().equals("String[]")) {
                return "[Ljava/lang/String;";
            }
            return "a";
        }  else if( type instanceof BuiltinType) {
            switch (type.toString()){
                case "INT32":
                    return "i";
                case "BOOLEAN":
                    return "i";
                case "VOID":
                    return "V";
                default:
                    throw new NotImplementedException("Type not implemented: " + type);
            }
        };


        return null;
    }

    public String getLoadInstruction(Type type, int reg, boolean iSArray) {
        if(iSArray) return "aload_" + reg;

        String prefix;

        if(type instanceof BuiltinType) {
            BuiltinType builtinType = (BuiltinType) type;

            prefix = switch (builtinType.getKind()) {
                case INT32 -> "i";
                case BOOLEAN -> "i";
                default -> "a";
            };
        }else{
            prefix = "a";
        }

        if(reg>=0 && reg<=3) return prefix + "load_" + reg;

        return prefix + "load " + reg;
    }

    public String getStoreInstruction(Type varType, int regIndex) {
        String instrPrefix;

        // Determinar o prefixo com base no tipo
        if (varType instanceof BuiltinType baseType) {
            instrPrefix = switch (baseType.getKind()) {
                case INT32, BOOLEAN -> "i";
                default -> "a"; // Outros tipos primitivos são tratados como referência
            };
        } else {
            instrPrefix = "a"; // Arrays e objetos usam instruções de referência
        }

        // Otimização para registradores de 0 a 3
        if (regIndex <= 3) {
            return instrPrefix + "store_" + regIndex;
        }

        // Forma geral para registradores maiores
        return instrPrefix + "store " + regIndex;
    }

    public String getArrayStorePrefix(Type elementType) {
        if (elementType instanceof BuiltinType builtin) {
            return switch (builtin.getKind()) {
                case INT32 -> "iastore";
                case BOOLEAN -> "bastore";
                default -> "aastore"; // Outros tipos primitivos são tratados como referências
            };
        }

        // Por padrão, assume-se armazenamento de referência
        return "aastore";
    }

}
