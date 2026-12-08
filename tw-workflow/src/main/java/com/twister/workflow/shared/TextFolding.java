package com.twister.workflow.shared;

import java.util.Locale;

/**
 * Shared folding for searches that ignore case. Java-side matching, the in-memory fakes and the database's
 * {@code tw_fold} SQL function all use it (see tw-docs/adr/0009).
 */
public final class TextFolding {

    private TextFolding() {}

    /**
     * The text in lower case, with {@code ё} as {@code е}, as most people type it without the dots; {@code null} for
     * {@code null}.
     */
    public static String fold(String text) {
        // ё (U+0451) and е (U+0435) look alike; after lowercasing, Ё is covered too.
        return text == null ? null : text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }
}
