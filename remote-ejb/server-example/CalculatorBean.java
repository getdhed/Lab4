package com.example.ejb;

import com.example.service.Calculator;
import jakarta.ejb.Remote;
import jakarta.ejb.Stateless;

/** Example for GlassFish 7/8. Agree on this contract before deployment. */
@Stateless(name = "CalculatorBean")
@Remote(CalculatorRemote.class)
public class CalculatorBean implements CalculatorRemote {
    @Override
    public String calculate(String expression) {
        return Calculator.calculate(expression).toPlainString();
    }
}
