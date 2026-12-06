package com.twister.workflow.shared;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Names of reference data as people type and search them. Compared in Java rather than in SQL, because SQLite folds
 * the case of ASCII letters only and the names are mostly Cyrillic; the lists are short enough to load whole.
 */
public final class Names {

    private Names() {}

    /** The text without surrounding blanks, {@code null} if nothing is left. */
    public static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /** Whether an item other than {@code self} already has this name, ignoring case. */
    public static <T> boolean taken(
            Collection<T> items, Function<T, Object> id, Function<T, String> name, String wanted, Object self) {
        String key = lower(wanted);
        return items.stream()
                .anyMatch(item -> !Objects.equals(id.apply(item), self)
                        && name.apply(item) != null
                        && lower(name.apply(item)).equals(key));
    }

    /**
     * Whether each word of the query occurs in one of the texts, ignoring case; a blank query matches everything.
     *
     * @param texts may contain {@code null}s
     */
    public static boolean matches(String query, String... texts) {
        String clean = clean(query);
        if (clean == null) {
            return true;
        }
        return Arrays.stream(clean.split("\\s+"))
                .map(Names::lower)
                .allMatch(word -> Stream.of(texts)
                        .filter(Objects::nonNull)
                        .anyMatch(text -> lower(text).contains(word)));
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
