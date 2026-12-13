package com.twister.desktop.shared;

/**
 * Why a list shows nothing, so its placeholder can say so and offer the way out.
 *
 * @param query the search text that matched nothing, {@code null} unless the reason is {@link Reason#NOT_FOUND}
 */
public record EmptyList(Reason reason, String query) {

    public static final EmptyList NOTHING_YET = new EmptyList(Reason.NOTHING_YET, null);
    public static final EmptyList FILTERED_OUT = new EmptyList(Reason.FILTERED_OUT, null);

    public static EmptyList notFound(String query) {
        return new EmptyList(Reason.NOT_FOUND, query);
    }

    public enum Reason {
        /** Nothing is stored yet: the way out is to add the first one. */
        NOTHING_YET,
        /** Something is stored, but the filter other than the search hides all of it. */
        FILTERED_OUT,
        /** The search matched nothing; it wins over the other filters. */
        NOT_FOUND
    }
}
