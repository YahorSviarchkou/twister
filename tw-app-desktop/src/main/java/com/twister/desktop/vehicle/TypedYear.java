package com.twister.desktop.vehicle;

import com.twister.domain.shared.DomainException;
import java.util.regex.Pattern;

/** The year field of a vehicle form; which years are possible is checked when the vehicle is stored. */
public final class TypedYear {

    private static final Pattern FOUR_DIGITS = Pattern.compile("\\d{4}");

    private TypedYear() {}

    /**
     * @return {@code null} for a blank field
     * @throws DomainException {@code vehicle.year.invalid} if it is not four digits
     */
    public static Integer parse(String typed) {
        if (typed == null || typed.isBlank()) {
            return null;
        }
        String year = typed.strip();
        if (!FOUR_DIGITS.matcher(year).matches()) {
            throw new DomainException("vehicle.year.invalid", year);
        }
        return Integer.valueOf(year);
    }
}
