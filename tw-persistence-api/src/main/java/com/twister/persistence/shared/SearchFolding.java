package com.twister.persistence.shared;

import com.twister.workflow.shared.TextFolding;

/**
 * SQL support for searches on folded text. SQLite's built-in case handling covers only ASCII. Stored text goes
 * through the {@value #FUNCTION} function that {@link SearchFunctionDataSource} adds to each SQLite connection,
 * and {@link #containsPattern} folds the search term with the same {@link TextFolding#fold} method.
 */
public final class SearchFolding {

    /** The SQL function that applies {@link TextFolding#fold} to a column: {@code tw_fold(c.surname) LIKE :pattern}. */
    public static final String FUNCTION = "tw_fold";

    /** The escape character of {@link #containsPattern} patterns, for {@code LIKE ... ESCAPE '\'}. */
    public static final char ESCAPE = '\\';

    private SearchFolding() {}

    /** A {@code LIKE} pattern for folded text that contains the folded term; a {@code %} or {@code _} is literal. */
    public static String containsPattern(String term) {
        String escaped = TextFolding.fold(term)
                .replace(String.valueOf(ESCAPE), String.valueOf(ESCAPE) + ESCAPE)
                .replace("%", ESCAPE + "%")
                .replace("_", ESCAPE + "_");
        return "%" + escaped + "%";
    }
}
