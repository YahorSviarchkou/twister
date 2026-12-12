package com.twister.domain.access;

import com.twister.domain.shared.DomainException;
import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/** The canonical owner recovery code. Its text is hidden by {@link #toString()}. */
public record RecoveryCode(String value) {

    private static final int LENGTH = 8;
    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final Pattern SEPARATORS = Pattern.compile("[\\s-]", Pattern.UNICODE_CHARACTER_CLASS);

    // The three Windows Russian letter rows, followed by the Ukrainian differences.
    private static final String CYRILLIC_KEYS = "ЙЦУКЕНГШЩЗХЪФЫВАПРОЛДЖЭЯЧСМИТЬБЮІЇЄҐ";
    private static final String LATIN_KEYS = "QWERTYUIOP[]ASDFGHJKL;'ZXCVBNM,.S]'`";

    public RecoveryCode {
        if (value == null || value.length() != LENGTH || !value.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0)) {
            throw new DomainException("access.recovery.code.format");
        }
    }

    public static RecoveryCode parse(String typed) {
        return new RecoveryCode(normalize(typed));
    }

    public static String normalize(String typed) {
        if (typed == null) {
            return "";
        }
        String text = SEPARATORS.matcher(typed).replaceAll("").toUpperCase(Locale.ROOT);
        var normalized = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char key = text.charAt(i);
            int index = CYRILLIC_KEYS.indexOf(key);
            normalized.append(index < 0 ? key : LATIN_KEYS.charAt(index));
        }
        return normalized.toString();
    }

    public static RecoveryCode random(RandomGenerator random) {
        var value = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            value.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new RecoveryCode(value.toString());
    }

    public String formatted() {
        return value.substring(0, 4) + "-" + value.substring(4);
    }

    @Override
    public String toString() {
        return "RecoveryCode[****]";
    }
}
