package com.twister.persistence.shared.backup;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies the database with {@code VACUUM INTO}: a consistent, compact snapshot taken while the app keeps running
 * (tw-docs/adr/0009). A copy gets its name only once it is complete and checked, so every {@code twister-*.db} in the
 * folder can be restored. A failed copy is logged and reported in the {@link BackupResult}; the data itself is
 * untouched by it.
 */
public class SqliteBackup {

    private static final Logger log = LoggerFactory.getLogger(SqliteBackup.class);

    // No ':' (not allowed in Windows file names); the names sort by time.
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final String PREFIX = "twister-";
    private static final String SUFFIX = ".db";
    private static final String UNFINISHED = ".part";
    private static final Pattern COPY =
            Pattern.compile("twister-\\d{8}-\\d{6}-\\d{3}-(?:schema-(?<schema>[\\d.]+)|[a-z]+)\\.db");
    private static final int KEPT_SCHEMAS = 3;

    private final DataSource dataSource;
    private final Clock clock;
    private final BackupProperties properties;

    public SqliteBackup(DataSource dataSource, Clock clock, BackupProperties properties) {
        this.dataSource = dataSource;
        this.clock = clock;
        this.properties = properties;
    }

    /**
     * Writes a copy and deletes the oldest ones beyond {@link BackupProperties#keep()}.
     *
     * @param reason a short lowercase word in the file name, for example {@code startup}
     */
    public BackupResult create(String reason) {
        return copy(reason);
    }

    /**
     * Writes a copy that the ordinary ones do not push out: an app that knows only this schema cannot open the
     * migrated database. The newest copy of each of the last three schema versions stays.
     *
     * @param schemaVersion the version of the database before the migration
     */
    public BackupResult createBeforeMigration(String schemaVersion) {
        return copy("schema-" + schemaVersion);
    }

    // One at a time: the copy on exit may meet the daily one still running.
    private synchronized BackupResult copy(String label) {
        try {
            if (isEmpty()) {
                return new BackupResult.NothingToCopy();
            }
            Path directory = Files.createDirectories(properties.directory());
            deleteUnfinished(directory);
            Path target = directory.resolve(
                    PREFIX + STAMP.format(clock.instant().atZone(clock.getZone())) + "-" + label + SUFFIX);
            Path unfinished = directory.resolve(target.getFileName() + UNFINISHED);
            try {
                copyInto(unfinished);
                // SQLite does not flush this file, and a power cut after the rename must not leave half of it.
                try (var channel = FileChannel.open(unfinished, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                Files.move(unfinished, target, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(unfinished);
            }
            log.info("Database copied to {}", target);
            deleteOldCopies(directory, target);
            return new BackupResult.Copied(target);
        } catch (IOException | SQLException | RuntimeException e) {
            log.warn("Could not copy the database to {}", properties.directory(), e);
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

    // Left by a crash in the middle of a copy.
    private static void deleteUnfinished(Path directory) {
        try {
            for (Path file : files(directory)) {
                String name = file.getFileName().toString();
                if (name.endsWith(UNFINISHED)
                        && COPY.matcher(name.substring(0, name.length() - UNFINISHED.length()))
                                .matches()) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not delete unfinished copies in {}", directory, e);
        }
    }

    /**
     * The new copy is good whatever happens here, so a file that cannot be deleted is only logged.
     *
     * @param made the copy just made: it stays even if the clock was set back and others look newer
     */
    private void deleteOldCopies(Path directory, Path made) {
        int ordinary = 0;
        Set<String> schemas = new HashSet<>();
        try {
            for (Path file : files(directory)) {
                Matcher copy = COPY.matcher(file.getFileName().toString());
                if (!copy.matches()) {
                    continue;
                }
                String schema = copy.group("schema");
                // Several copies of one schema come from an update that failed and was tried again.
                boolean kept = schema == null
                        ? ++ordinary <= properties.keep()
                        : schemas.size() < KEPT_SCHEMAS && schemas.add(schema);
                if (!kept && !file.equals(made)) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not delete old copies in {}", directory, e);
        }
    }

    /** The newest copy first. */
    private static List<Path> files(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(
                                    (Path file) -> file.getFileName().toString())
                            .reversed())
                    .toList();
        }
    }
}
