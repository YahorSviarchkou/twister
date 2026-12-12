package com.twister.persistence;

import java.nio.file.Path;

public final class SqliteTestDatabase {

    private SqliteTestDatabase() {}

    /** The datasource settings of the desktop app. */
    public static String url(Path file) {
        return "jdbc:sqlite:" + file + "?foreign_keys=on&journal_mode=WAL&busy_timeout=5000&transaction_mode=IMMEDIATE";
    }
}
