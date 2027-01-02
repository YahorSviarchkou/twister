package com.twister.workflow.shared;

/**
 * How serial and frame numbers are compared. They are stored as the desk typed them, and people write the same number
 * with and without spaces or hyphens, so a search leaves these out on both sides. Shared with the storage, like {@link
 * TextFolding}.
 */
public final class SerialNumbers {

    /** What a comparison leaves out. */
    public static final String SPACE = " ";

    public static final String HYPHEN = "-";

    // Fewer characters are found in too many numbers, and every phone fragment would bring up strangers.
    private static final int PART_MIN = 4;

    private SerialNumbers() {}

    /** The number as it is compared; {@code null} for {@code null}. */
    public static String key(String number) {
        return number == null
                ? null
                : TextFolding.fold(number).replace(SPACE, "").replace(HYPHEN, "");
    }

    /** Whether a typed text is worth looking for inside serial numbers: long enough and with a digit, unlike a name. */
    public static boolean maybePartOf(String text) {
        return !Digits.of(text).isEmpty() && key(text).length() >= PART_MIN;
    }
}
