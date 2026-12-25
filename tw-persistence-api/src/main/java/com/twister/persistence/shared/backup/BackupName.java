package com.twister.persistence.shared.backup;

import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The name of a copy, {@code twister-<time>-<reason>.db}. A copy made before a migration has the schema version it
 * holds for its reason, {@code schema-14}.
 *
 * @param at the local time of the PC
 * @param schema the schema version, {@code null} for an ordinary copy
 */
record BackupName(LocalDateTime at, String reason, String schema) implements Comparable<BackupName> {

    static final String UNFINISHED = ".part";

    // No ':' (not allowed in Windows file names); the names sort by time.
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final Pattern NAME =
            Pattern.compile("twister-(\\d{8}-\\d{6}-\\d{3})-(schema-([\\d.]+)|[a-z]+)\\.db");

    static BackupName of(Instant now, ZoneId zone, String reason) {
        return parse("twister-" + STAMP.format(now.atZone(zone)) + "-" + reason + ".db")
                .orElseThrow(() -> new IllegalArgumentException("Not a reason for a file name: " + reason));
    }

    /** Empty for a file the app did not name. */
    static Optional<BackupName> parse(String fileName) {
        Matcher name = NAME.matcher(fileName);
        if (!name.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BackupName(LocalDateTime.parse(name.group(1), STAMP), name.group(2), name.group(3)));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    static Optional<BackupName> of(Path file) {
        return parse(file.getFileName().toString());
    }

    static boolean isUnfinished(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(UNFINISHED)
                && parse(name.substring(0, name.length() - UNFINISHED.length())).isPresent();
    }

    boolean ordinary() {
        return schema == null;
    }

    @Override
    public int compareTo(BackupName other) {
        return toString().compareTo(other.toString());
    }

    /** The file name. */
    @Override
    public String toString() {
        return "twister-" + STAMP.format(at) + "-" + reason + ".db";
    }
}
