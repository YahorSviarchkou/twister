package com.twister.domain.access;

import com.twister.domain.shared.DomainException;
import java.util.Objects;

/** The digits a staff member signs in with: 4 to 6 ASCII digits. Never logged: {@link #toString()} hides them. */
public record Pin(String digits) {

    private static final int MIN_LENGTH = 4;
    private static final int MAX_LENGTH = 6;

    public Pin {
        Objects.requireNonNull(digits, "digits");
        if (digits.length() < MIN_LENGTH || digits.length() > MAX_LENGTH || !onlyAsciiDigits(digits)) {
            // No arguments: the digits must not reach the log.
            throw new DomainException("access.pin.format");
        }
    }

    // Not Character.isDigit: it accepts digits of other scripts, which the keypad cannot type again.
    private static boolean onlyAsciiDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return "Pin[****]";
    }
}
