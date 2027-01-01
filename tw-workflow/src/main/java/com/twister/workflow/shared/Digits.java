package com.twister.workflow.shared;

import java.util.regex.Pattern;

/** The digits of a typed text, by which phones are compared and searched. */
public final class Digits {

    private static final Pattern NOT_DIGIT = Pattern.compile("\\D");

    private Digits() {}

    public static String of(String text) {
        return NOT_DIGIT.matcher(text).replaceAll("");
    }
}
