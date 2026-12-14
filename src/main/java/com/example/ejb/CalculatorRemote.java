package com.example.ejb;

/** Shared contract: the same package and method signature on both computers. */
public interface CalculatorRemote {
    String calculate(String expression);
}
