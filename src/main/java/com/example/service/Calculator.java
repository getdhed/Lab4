package com.example.service;

import java.math.BigDecimal;
import java.math.MathContext;

/** Вычисление без скобок: сначала * и /, затем + и -. */
public class Calculator {
    private final String expression;
    private int position;

    private Calculator(String expression) {
        this.expression = expression;
    }

    public static BigDecimal calculate(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("Введите выражение.");
        }
        if (expression.length() > 500) {
            throw new IllegalArgumentException("Выражение должно быть не длиннее 500 символов.");
        }
        Calculator calculator = new Calculator(expression);
        BigDecimal result = calculator.sum();
        calculator.skipSpaces();
        if (calculator.position != expression.length()) {
            throw new IllegalArgumentException("Разрешены только числа и операции + - * / без скобок.");
        }
        result = result.stripTrailingZeros();
        return result.scale() < 0 ? result.setScale(0) : result;
    }

    private BigDecimal sum() {
        BigDecimal result = product();
        while (true) {
            skipSpaces();
            if (take('+')) {
                result = result.add(product());
            } else if (take('-')) {
                result = result.subtract(product());
            } else {
                return result;
            }
        }
    }

    private BigDecimal product() {
        BigDecimal result = number();
        while (true) {
            skipSpaces();
            if (take('*')) {
                result = result.multiply(number());
            } else if (take('/')) {
                BigDecimal divisor = number();
                if (divisor.signum() == 0) {
                    throw new IllegalArgumentException("Деление на ноль.");
                }
                result = result.divide(divisor, MathContext.DECIMAL64);
            } else {
                return result;
            }
        }
    }

    private BigDecimal number() {
        skipSpaces();
        boolean negative = take('-');
        if (!negative) {
            take('+');
        }
        skipSpaces();
        int start = position;
        boolean dot = false;
        boolean digit = false;
        while (position < expression.length()) {
            char ch = expression.charAt(position);
            if (ch >= '0' && ch <= '9') {
                digit = true;
                position++;
            } else if (ch == '.' && !dot) {
                dot = true;
                position++;
            } else {
                break;
            }
        }
        if (!digit) {
            throw new IllegalArgumentException("Ожидается число в позиции " + (start + 1) + ".");
        }
        BigDecimal value = new BigDecimal(expression.substring(start, position));
        return negative ? value.negate() : value;
    }

    private boolean take(char ch) {
        if (position < expression.length() && expression.charAt(position) == ch) {
            position++;
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (position < expression.length() && Character.isWhitespace(expression.charAt(position))) {
            position++;
        }
    }
}
