package com.twister.workflow.shared;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/** Cleans, compares and searches reference names in Java. */
public final class Names {

    private Names() {}

    /** The text without surrounding blanks, {@code null} if nothing is left. */
    public static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /**
     * Whether an item other than {@code self} already has this name, ignoring case.
     * The letter {@code ё} is deliberately not folded here.
     */
    public static <T> boolean taken(
            Collection<T> items, Function<T, Object> id, Function<T, String> name, String wanted, Object self) {
        String key = lower(wanted);
        return items.stream()
                .anyMatch(item -> !Objects.equals(id.apply(item), self)
                        && name.apply(item) != null
                        && lower(name.apply(item)).equals(key));
    }

    /**
     * Whether each word of the query occurs in one of the texts, ignoring case and reading {@code ё} as {@code е}.
     * A blank query matches everything.
     *
     * @param texts may contain {@code null}s
     */
    public static boolean matches(String query, String... texts) {
        String clean = clean(query);
        if (clean == null) {
            return true;
        }
        return Arrays.stream(clean.split("\\s+"))
                .map(TextFolding::fold)
                .allMatch(word -> Stream.of(texts)
                        .filter(Objects::nonNull)
                        .anyMatch(text -> TextFolding.fold(text).contains(word)));
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
