package com.twister.domain.shared;

/**
 * Cleans and limits what people type. Lengths count characters, so that Cyrillic gets as much room as Latin letters.
 * A limit applies when a text is entered; one stored before the limit existed still opens.
 */
public final class Texts {

    private Texts() {}

    /**
     * The text without surrounding blanks, {@code null} if nothing is left.
     *
     * @throws DomainException with this key if more than {@code max} characters are left
     */
    public static String limited(String text, int max, String tooLongKey) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.codePointCount(0, stripped.length()) > max) {
            throw new DomainException(tooLongKey, max);
        }
        return stripped;
    }

    /**
     * As {@link #limited(String, int, String)} for a change: the text that is {@code stored} already passes at any
     * length, so that the rest of a form can be changed without shortening it.
     */
    public static String limited(String text, String stored, int max, String tooLongKey) {
        boolean kept = text != null && stored != null && text.strip().equals(stored.strip());
        return limited(text, kept ? Integer.MAX_VALUE : max, tooLongKey);
    }
}
