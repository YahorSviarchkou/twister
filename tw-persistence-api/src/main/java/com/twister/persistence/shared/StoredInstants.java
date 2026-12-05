package com.twister.persistence.shared;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * How points in time are stored: ISO-8601 text in UTC with all nine fraction digits, for example {@code
 * 2026-12-05T10:00:00.123456789Z}. SQLite has no date type (tw-docs/adr/0009); the fixed width keeps the text sortable
 * and loses nothing of the clock's precision.
 */
public final class StoredInstants {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC);

    private StoredInstants() {}

    public static String format(Instant instant) {
        return instant == null ? null : FORMAT.format(instant);
    }

    public static Instant parse(String text) {
        return text == null ? null : Instant.parse(text);
    }
}
