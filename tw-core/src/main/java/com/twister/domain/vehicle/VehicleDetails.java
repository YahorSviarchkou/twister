package com.twister.domain.vehicle;

import com.twister.domain.shared.DomainException;

/**
 * What the desk writes down about a vehicle, checked when it is entered: a {@link Vehicle} stored before a limit
 * existed still opens. Every text is stripped of surrounding blanks; an optional one left blank is {@code null}.
 * Lengths count characters, so that Cyrillic gets as much room as Latin letters.
 *
 * @param name required; how the workshop tells the vehicle apart, not unique
 * @param serialNumber the serial or frame number, as it is written on the vehicle, with plain hyphens and spaces
 */
public record VehicleDetails(
        String name, String model, Integer issueYear, String serialNumber, String colour, String description) {

    public static final int NAME_MAX = 120;
    public static final int MODEL_MAX = 120;
    public static final int SERIAL_NUMBER_MAX = 60;
    public static final int COLOUR_MAX = 60;
    public static final int DESCRIPTION_MAX = 500;

    /**
     * @throws DomainException {@code vehicle.name.missing} without a name, {@code vehicle.<field>.tooLong} for a text
     *     over its limit
     */
    public VehicleDetails {
        name = clean(name, "name", NAME_MAX);
        if (name == null) {
            throw new DomainException("vehicle.name.missing");
        }
        model = clean(model, "model", MODEL_MAX);
        serialNumber = clean(plain(serialNumber), "serialNumber", SERIAL_NUMBER_MAX);
        colour = clean(colour, "colour", COLOUR_MAX);
        description = clean(description, "description", DESCRIPTION_MAX);
    }

    // A number copied from a document may have dashes and spaces that look usual but are other characters, and a search
    // typed on the keyboard would not find it.
    private static String plain(String number) {
        return number == null ? null : number.replaceAll("\\p{Pd}", "-").replaceAll("[\\p{Z}\\s]+", " ");
    }

    private static String clean(String text, String field, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.codePointCount(0, stripped.length()) > max) {
            throw new DomainException("vehicle." + field + ".tooLong", max);
        }
        return stripped;
    }
}
