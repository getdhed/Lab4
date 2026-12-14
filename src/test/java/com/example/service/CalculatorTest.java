package com.example.service;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CalculatorTest {
    private void check(String expression, String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(Calculator.calculate(expression)), expression);
    }

    @Test
    void precedenceAndAssociativity() {
        check("2+4*7", "30");
        check("20/5*2", "8");
        check("10-3-2", "5");
        check("2*3+8/4-1", "7");
    }

    @Test
    void decimalsSignsAndSpaces() {
        check(" -2 + 4 * -3 ", "-14");
        check("0.1+0.2", "0.3");
        check("1--2", "3");
        check(".5 * 8", "4");
        check("7/2", "3.5");
        check("0", "0");
    }

    @Test
    void invalidExpressions() {
        for (String expression : new String[] {"", " ", "2+", "2**3", "(2+4)*7", "abc", "2 4",
                "1.2.3", ".", "1/0", "0/0", "2^3", "1,5+2", "9".repeat(501)}) {
            assertThrows(IllegalArgumentException.class, () -> Calculator.calculate(expression), expression);
        }
        assertThrows(IllegalArgumentException.class, () -> Calculator.calculate(null));
    }
}
