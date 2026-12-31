package com.pulseopt.util;

/**
 * Fast exception-free ASCII non-negative integer parser for IntegerProperty.getValue(String).
 * Returns -1 on non-digit or overflow, -2 if signed ('+' or '-') so caller can defer to vanilla Integer.parseInt.
 */
public final class PropertyParseHelper {
    private PropertyParseHelper() {
    }

    public static int parseFastNonNegative(String s) {
        if (s == null) {
            return -1;
        }
        int len = s.length();
        if (len == 0) {
            return -1;
        }
        char c0 = s.charAt(0);
        if (len == 1) {
            int d = c0 - '0';
            return (d >= 0 && d <= 9) ? d : -1;
        }
        if (c0 == '+' || c0 == '-') {
            return -2;
        }
        if (len > 9) {
            return -2;
        }
        int acc = c0 - '0';
        if (acc < 0 || acc > 9) {
            return -1;
        }
        for (int i = 1; i < len; i++) {
            int d = s.charAt(i) - '0';
            if (d < 0 || d > 9) {
                return -1;
            }
            acc = acc * 10 + d;
        }
        return acc;
    }
}
