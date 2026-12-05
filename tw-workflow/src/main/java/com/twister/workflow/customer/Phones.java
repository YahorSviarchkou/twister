package com.twister.workflow.customer;

import com.twister.domain.shared.DomainException;
import java.util.regex.Pattern;

/**
 * Phone numbers as stored: only digits and a leading {@code +}, so that a search can compare digits and the same
 * number typed with spaces, dashes or brackets is the same number.
 */
public final class Phones {

    // Separators people type between the digits; a plus only in front.
    private static final Pattern TYPED = Pattern.compile("\\+?[\\d\\s().-]+");
    private static final Pattern NOT_DIGIT = Pattern.compile("\\D");

    private Phones() {}

    public static String digits(String text) {
        return NOT_DIGIT.matcher(text).replaceAll("");
    }

    /**
     * The phone as stored, or {@code null} for a blank one.
     *
     * @throws DomainException {@code customer.phone.invalid} for letters or other signs, or no digits at all
     */
    static String normalised(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String typed = phone.strip();
        String digits = digits(typed);
        if (!TYPED.matcher(typed).matches() || digits.isEmpty()) {
            throw new DomainException("customer.phone.invalid");
        }
        return typed.startsWith("+") ? "+" + digits : digits;
    }
}
