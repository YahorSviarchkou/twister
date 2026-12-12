package com.twister.persistence;

import java.nio.file.Path;

public final class SqliteTestDatabase {

    private SqliteTestDatabase() {}

    /**
     * The datasource settings of the desktop app, so that tests meet what it meets: some statements, like a change of
     * {@code journal_mode}, fail with them in place.
     */
    public static String url(Path file) {
        return "jdbc:sqlite:" + file + "?foreign_keys=on&journal_mode=WAL&busy_timeout=5000";
    }
}
