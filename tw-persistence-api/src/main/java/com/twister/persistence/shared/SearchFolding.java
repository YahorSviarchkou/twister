package com.twister.persistence.shared;

import java.util.Locale;

/**
 * Folds text for searches that ignore case, the same way in Java and in SQL. SQLite's {@code lower()}, {@code upper()}
 * and {@code LIKE} fold ASCII letters only, so a Cyrillic name would be found only in its exact case: stored text goes
 * through the {@value #FUNCTION} function that {@link SearchFunctionDataSource} adds to every connection, and the
 * search term through {@link #fold} before it becomes a pattern.
 */
public final class SearchFolding {

    /** The SQL function that applies {@link #fold} to a column: {@code tw_fold(c.surname) LIKE :pattern}. */
    public static final String FUNCTION = "tw_fold";

    /** The escape character of {@link #containsPattern} patterns, for {@code LIKE ... ESCAPE '\'}. */
    public static final char ESCAPE = '\\';

    private SearchFolding() {}

    /**
     * The text in lower case, with {@code ё} as {@code е}, as most people type it without the dots; {@code null} for
     * {@code null}.
     */
    public static String fold(String text) {
        // ё (U+0451) and е (U+0435) look alike; after lowercasing, Ё is covered too.
        return text == null ? null : text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    /** A {@code LIKE} pattern for folded text that contains the folded term; a {@code %} or {@code _} is literal. */
    public static String containsPattern(String term) {
        String escaped = fold(term)
                .replace(String.valueOf(ESCAPE), String.valueOf(ESCAPE) + ESCAPE)
                .replace("%", ESCAPE + "%")
                .replace("_", ESCAPE + "_");
        return "%" + escaped + "%";
    }
}
