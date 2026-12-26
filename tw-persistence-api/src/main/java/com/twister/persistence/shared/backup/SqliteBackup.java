package com.twister.persistence.shared.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies the database with {@code VACUUM INTO}: a consistent, compact snapshot taken while the app keeps running
 * (tw-docs/adr/0009). A copy gets its name only once it is complete and checked, so every {@link BackupName} in the
 * folder can be restored. A failed copy is logged and reported in the {@link BackupResult}; the data itself is
 * untouched by it.
 */
public class SqliteBackup {

    private static final Logger log = LoggerFactory.getLogger(SqliteBackup.class);

    private final DataSource dataSource;
    private final Clock clock;
    private final Path directory;
    private final BackupFolder folder;
    private final BackupState state;

    /** Does not remember failures. */
    public SqliteBackup(DataSource dataSource, Clock clock, BackupProperties properties) {
        this(dataSource, clock, properties, new BackupState(null));
    }

    SqliteBackup(DataSource dataSource, Clock clock, BackupProperties properties, BackupState state) {
        this.dataSource = dataSource;
        this.clock = clock;
        this.directory = properties.directory();
        this.folder = new BackupFolder(directory, properties.retention());
        this.state = state;
    }

    /**
     * Writes a copy and deletes the ones that expired; see {@link BackupRetention}.
     *
     * @param reason a short lowercase word in the file name, for example {@code startup}
     */
    public BackupResult create(String reason) {
        return copy(reason);
    }

    /**
     * Writes a copy that the ordinary ones do not push out: an app that knows only this schema cannot open the
     * migrated database.
     *
     * @param schemaVersion the version of the database before the migration
     */
    public BackupResult createBeforeMigration(String schemaVersion) {
        return copy("schema-" + schemaVersion);
    }

    // One at a time: the copy on exit may meet the daily one still running.
    private synchronized BackupResult copy(String reason) {
        try {
            if (isEmpty()) {
                return new BackupResult.NothingToCopy();
            }
            Files.createDirectories(directory);
            Path copy = folder.add(BackupName.of(clock.instant(), clock.getZone(), reason), this::copyInto);
            log.info("Database copied to {}", copy);
            state.works(BackupState.MAIN_FAILING);
            return new BackupResult.Copied(copy);
        } catch (IOException | SQLException | RuntimeException e) {
            log.warn("Could not copy the database to {}", directory, e);
            state.fails(BackupState.MAIN_FAILING, clock.instant());
            return new BackupResult.Failed(e);
        }
    }

    private boolean isEmpty() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            return isEmpty(connection, "main");
        }
    }

    private static boolean isEmpty(Connection connection, String database) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT count(*) FROM " + database + ".sqlite_schema")) {
            return !rows.next() || rows.getInt(1) == 0;
        }
    }

    /** {@code VACUUM INTO} fails inside a transaction, so it gets its own connection in auto-commit mode. */
    private void copyInto(Path target) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(true);
            // Bound parameters, so quotes and letters outside ASCII in the path need no escaping.
            executeWith(connection, "VACUUM INTO ?", target);
            executeWith(connection, "ATTACH ? AS finished_copy", target);
            try {
                check(connection);
            } finally {
                try (var detach = connection.createStatement()) {
                    detach.execute("DETACH finished_copy");
                }
            }
        }
    }

    private static void executeWith(Connection connection, String sql, Path file) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, file.toString());
            statement.execute();
        }
    }

    private static void check(Connection connection) throws SQLException {
        // ATTACH creates a missing file, and an empty database passes the checks below.
        if (isEmpty(connection, "finished_copy")) {
            throw new SQLException("The copy is empty");
        }
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("PRAGMA finished_copy.quick_check(1)")) {
                String found = rows.next() ? rows.getString(1) : "no answer";
                if (!"ok".equals(found)) {
                    throw new SQLException("The copy is damaged: " + found);
                }
            }
            try (var rows = statement.executeQuery("PRAGMA finished_copy.foreign_key_check")) {
                if (rows.next()) {
                    throw new SQLException("The copy is damaged: a row of %s refers to a missing row of %s"
                            .formatted(rows.getString(1), rows.getString(3)));
                }
            }
        }
    }
}
