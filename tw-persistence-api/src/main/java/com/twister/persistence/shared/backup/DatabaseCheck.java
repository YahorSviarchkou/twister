package com.twister.persistence.shared.backup;

import java.sql.Connection;
import java.sql.SQLException;

/** Whether a finished database file can be trusted. */
final class DatabaseCheck {

    private DatabaseCheck() {}

    static boolean isEmpty(Connection connection, String database) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT count(*) FROM " + database + ".sqlite_schema")) {
            return !rows.next() || rows.getInt(1) == 0;
        }
    }

    /**
     * @param database the name of the database on the connection: {@code main} or that of an attached one
     * @throws SQLException if it is empty, damaged or refers to missing rows
     */
    static void require(Connection connection, String database) throws SQLException {
        // SQLite creates a missing file, and an empty database passes the checks below.
        if (isEmpty(connection, database)) {
            throw new SQLException("The database is empty");
        }
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("PRAGMA " + database + ".quick_check(1)")) {
                String found = rows.next() ? rows.getString(1) : "no answer";
                if (!"ok".equals(found)) {
                    throw new SQLException("The database is damaged: " + found);
                }
            }
            try (var rows = statement.executeQuery("PRAGMA " + database + ".foreign_key_check")) {
                if (rows.next()) {
                    throw new SQLException("The database is damaged: a row of %s refers to a missing row of %s"
                            .formatted(rows.getString(1), rows.getString(3)));
                }
            }
        }
    }
}
