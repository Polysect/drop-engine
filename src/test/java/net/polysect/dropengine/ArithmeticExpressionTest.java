package net.polysect.dropengine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArithmeticExpressionTest {
    @ParameterizedTest
    @CsvSource({"2+3*4,14", "(2+3)*4,20", "-(-2)+.5,2.5", "12/3/2,2", "3--2,5", "2 * +3,6", "1.25+2.75,4"})
    void preservesLegacyArithmetic(String expression, double expected) {
        assertEquals(expected, ArithmeticExpression.evaluate(expression));
    }

    @Test
    void emptyExpressionRetainsZeroFallback() {
        assertEquals(0.0, ArithmeticExpression.evaluate(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1+", "(2+3", "2x", "2..3", "#index", " "})
    void rejectsMalformedExpressions(String expression) {
        assertThrows(NumberFormatException.class, () -> ArithmeticExpression.evaluate(expression));
    }
}
