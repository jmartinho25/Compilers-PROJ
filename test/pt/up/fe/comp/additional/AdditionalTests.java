package pt.up.fe.comp.additional;

import org.junit.Test;
import pt.up.fe.comp.TestUtils;
import pt.up.fe.specs.util.SpecsIo;
import static org.junit.Assert.assertTrue;

public class AdditionalTests {

    private static String getResource(String filename) {
        return SpecsIo.getResource("pt/up/fe/comp/additional/" + filename);
    }

    private static void testSymbolTable(String filename, String expectedError) {
        var parseResult = TestUtils.parse(getResource(filename));
        TestUtils.noErrors(parseResult.getReports());

        try {
            TestUtils.analyse(parseResult);
        } catch (RuntimeException e) {
            // Verifica se a mensagem de erro contém o texto esperado
            assertTrue("Error message should contain '" + expectedError + "' but was: " + e.getMessage(),
                    e.getMessage().contains(expectedError));
            return; // Teste passou
        }
        // Se chegou aqui, não houve exceção
        assertTrue("Expected error '" + expectedError + "' but no error was thrown", false);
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