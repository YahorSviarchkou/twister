package com.twister.workflow.shared;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Texts;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/** Cleans, compares and searches reference names in Java. */
public final class Names {

    private Names() {}

    /** The longest name of a service, a spare, a type or a brand. */
    private static final int NAME_MAX = 120;

    private static final int DESCRIPTION_MAX = 500;

    /**
     * A name typed for an item of a catalogue, without surrounding blanks.
     *
     * @param stored the name the item has now, kept at any length; {@code null} for a new item
     * @param what the kind of item, for example {@code spare}
     * @throws DomainException {@code <what>.name.missing} or {@code <what>.name.tooLong}
     */
    public static String required(String what, String typed, String stored) {
        String name = Texts.limited(typed, stored, NAME_MAX, what + ".name.tooLong");
        if (name == null) {
            throw new DomainException(what + ".name.missing");
        }
        return name;
    }

    /**
     * A description typed for an item of a catalogue, {@code null} for a blank one.
     *
     * @param stored the description the item has now, kept at any length; {@code null} for none
     * @throws DomainException {@code <what>.description.tooLong}
     */
    public static String description(String what, String typed, String stored) {
        return Texts.limited(typed, stored, DESCRIPTION_MAX, what + ".description.tooLong");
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
        if (query == null || query.isBlank()) {
            return true;
        }
        return Arrays.stream(query.strip().split("\\s+"))
                .map(TextFolding::fold)
                .allMatch(word -> Stream.of(texts)
                        .filter(Objects::nonNull)
                        .anyMatch(text -> TextFolding.fold(text).contains(word)));
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
