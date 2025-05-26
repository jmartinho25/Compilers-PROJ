package pt.up.fe.comp.additional;

import org.junit.Test;
import pt.up.fe.comp.TestUtils;
import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.specs.util.SpecsIo;
import static org.junit.Assert.assertTrue;

public class AdditionalTests {

    private static String getResource(String filename) {
        return SpecsIo.getResource("pt/up/fe/comp/additional/" + filename);
    }

    private static void testSymbolTable(String filename, String expectedError) {
        var parseResult = TestUtils.parse(getResource(filename));
        TestUtils.noErrors(parseResult.getReports());

        // Em vez de esperar exceção, verificamos os reports
        JmmSemanticsResult semanticsResult = TestUtils.analyse(parseResult);
        
        // Verifica se há pelo menos um report que contém o texto esperado
        boolean hasExpectedError = semanticsResult.getReports().stream()
                .anyMatch(report -> report.getMessage().contains(expectedError));
        
        assertTrue("Expected a report containing '" + expectedError + "' but none was found", 
                hasExpectedError);
    }

    @Test
    public void testDuplicateFields() {
        testSymbolTable("DuplicateFields.jmm", "Duplicate field declaration");
    }

    @Test
    public void testDuplicateMethods() {
        testSymbolTable("DuplicateMethods.jmm", "Duplicate method declaration");
    }

    @Test
    public void testDuplicateParameters() {
        testSymbolTable("DuplicateParams.jmm", "Duplicate parameter declaration");
    }
}