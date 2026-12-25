package com.twister.persistence.shared.backup;

import com.twister.domain.shared.DomainException;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.DatabaseRestores;
import com.twister.workflow.backup.StartupRestore;
import com.twister.workflow.backup.StartupRestore.Problem;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.flywaydb.core.api.MigrationVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.SQLiteErrorCode;

/**
 * Puts a copy in the place of the database, before the data source opens it (tw-docs/adr/0009).
 *
 * <p>A checked copy waits beside the database as {@code twister.db.restore}; that file is the whole request. The next
 * start moves the database aside <em>together with</em> its {@code -wal} and {@code -shm} files, as SQLite would
 * otherwise replay the log of the old database over the restored one, and renames the waiting file last. A start that
 * is cut off in between is finished by the next one. What was replaced is kept in the {@code replaced} folder.
 */
class DatabaseRestore implements DatabaseRestores {

    static final String REPLACED = "replaced";
    static final String READY = ".restore";

    private static final Logger log = LoggerFactory.getLogger(DatabaseRestore.class);

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final String LOG = "-wal";
    private static final List<String> SIDE_FILES = List.of(LOG, "-shm", "-journal");

    private final Path database;
    private final Path ready;
    private final Path backups;
    private final BackupState state;
    private final Clock clock;
    private final StartupRestore app;

    DatabaseRestore(BackupProperties properties, BackupState state, Clock clock, StartupRestore app) {
        this.database = properties.database();
        this.ready = database == null ? null : sibling(READY);
        this.backups = properties.directory();
        this.state = state;
        this.clock = clock;
        this.app = app;
    }

    /** Finishes a prepared restore, or asks what to do if the database is missing or cannot be read. */
    void beforeOpening() {
        if (database == null) {
            return;
        }
        if (Files.exists(ready)) {
            replace();
            return;
        }
        Problem problem = problem();
        if (problem == null || problem == Problem.MISSING && neverHadOne()) {
            return;
        }
        log.warn("The database {} is {}", database, problem);
        String refused = null;
        while (true) {
            Optional<Path> chosen = app.choose(problem, copies(), refused);
            if (chosen.isEmpty()) {
                // Leftovers of the old database must not get into the new one.
                setAsideOrFail();
                return;
            }
            try {
                prepare(chosen.get());
                replace();
                return;
            } catch (DomainException e) {
                refused = e.messageKey();
            }
        }
    }

    @Override
    public List<DatabaseCopy> copies() {
        Map<BackupName, Path> found = new LinkedHashMap<>();
        for (Path directory : new Path[] {backups, state.folder()}) {
            if (directory == null || !Files.isDirectory(directory)) {
                continue;
            }
            try {
                var folder = new BackupFolder(directory, null);
                folder.copies().forEach(copy -> found.putIfAbsent(copy, folder.file(copy)));
            } catch (IOException | RuntimeException e) {
                log.warn("Could not list the copies in {}", directory, e);
            }
        }
        ZoneId zone = clock.getZone();
        return found.entrySet().stream()
                .sorted(Map.Entry.<BackupName, Path>comparingByKey(Comparator.reverseOrder()))
                .map(copy -> new DatabaseCopy(
                        copy.getValue(), copy.getKey().at().atZone(zone).toInstant()))
                .toList();
    }

    @Override
    public synchronized void prepare(Path file) {
        if (database == null || !Files.isRegularFile(file)) {
            throw new DomainException("backup.restore.missing");
        }
        Path unfinished = sibling(READY + BackupName.UNFINISHED);
        try {
            if (Files.exists(database) && Files.isSameFile(file, database)) {
                throw new DomainException("backup.restore.current");
            }
            delete(unfinished);
            Files.copy(file, unfinished);
            // A database taken from another PC as it was left there: its last changes are in the log beside it.
            Path itsLog = file.resolveSibling(file.getFileName() + LOG);
            if (Files.exists(itsLog)) {
                Files.copy(itsLog, Path.of(unfinished + LOG));
            }
            requireRestorable(unfinished);
            try (var channel = FileChannel.open(unfinished, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(unfinished, ready, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            log.info("{} is ready to replace the database", file);
        } catch (IOException e) {
            log.warn("Could not prepare {} to be restored", file, e);
            throw new DomainException("backup.restore.noSpace");
        } finally {
            try {
                delete(unfinished);
            } catch (IOException e) {
                log.warn("Could not delete {}", unfinished, e);
            }
        }
    }

    private void requireRestorable(Path file) {
        MigrationVersion version;
        // Closing the only connection also merges the log into the file and deletes it.
        try (Connection connection = open(file)) {
            DatabaseCheck.require(connection, "main");
            version = schemaVersion(connection);
        } catch (SQLException e) {
            log.warn("{} cannot be restored", file, e);
            throw new DomainException("backup.restore.damaged");
        }
        if (Files.exists(Path.of(file + LOG))) {
            log.warn("The log of {} could not be merged into it", file);
            throw new DomainException("backup.restore.damaged");
        }
        // The open database has the newest schema this build knows. Without one, the start itself refuses a newer copy.
        if (problem() == null) {
            try (Connection current = open(database)) {
                if (version.compareTo(schemaVersion(current)) > 0) {
                    throw new DomainException("backup.restore.newer");
                }
            } catch (SQLException e) {
                log.warn("Could not compare the schema version with that of {}", database, e);
            }
        }
    }

    /** Fails on a database that is not ours: it has no history of our migrations. */
    private static MigrationVersion schemaVersion(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery(
                        "SELECT version FROM flyway_schema_history WHERE success = 1 AND version IS NOT NULL")) {
            MigrationVersion newest = null;
            while (rows.next()) {
                var version = MigrationVersion.fromVersion(rows.getString(1));
                if (newest == null || version.compareTo(newest) > 0) {
                    newest = version;
                }
            }
            if (newest == null) {
                throw new SQLException("The database has no applied migration");
            }
            return newest;
        }
    }

    private void replace() {
        setAsideOrFail();
        try {
            Files.move(ready, database, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            // The old database is set aside and the copy still waits: the next start goes on from here.
            throw app.failed(e);
        }
        log.info("The database was replaced by the prepared copy");
    }

    /** Moves the database and its side files away together, or puts back what was moved and stops the start. */
    private void setAsideOrFail() {
        List<Path> files = new ArrayList<>();
        SIDE_FILES.forEach(suffix -> files.add(sibling(suffix)));
        files.add(database);
        files.removeIf(Files::notExists);
        if (files.isEmpty()) {
            return;
        }
        Path aside = database.resolveSibling(REPLACED)
                .resolve(STAMP.format(clock.instant().atZone(clock.getZone())));
        Map<Path, Path> moved = new LinkedHashMap<>();
        try {
            Files.createDirectories(aside);
            for (Path file : files) {
                Path target = aside.resolve(file.getFileName());
                Files.move(file, target, StandardCopyOption.ATOMIC_MOVE);
                moved.put(target, file);
            }
        } catch (IOException e) {
            if (putBack(moved)) {
                forgetPrepared();
            }
            throw app.failed(e);
        }
        log.info("The files of the replaced database are in {}", aside);
    }

    private static boolean putBack(Map<Path, Path> moved) {
        boolean complete = true;
        for (var file : moved.entrySet()) {
            try {
                Files.move(file.getKey(), file.getValue(), StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                log.error("Could not move {} back to {}", file.getKey(), file.getValue(), e);
                complete = false;
            }
        }
        return complete;
    }

    // The old database is whole again, so the next start opens it instead of failing the same way.
    private void forgetPrepared() {
        try {
            Files.deleteIfExists(ready);
        } catch (IOException e) {
            log.warn("Could not delete {}", ready, e);
        }
    }

    private Problem problem() {
        try {
            if (Files.notExists(database) || Files.size(database) == 0) {
                return Problem.MISSING;
            }
        } catch (IOException e) {
            log.warn("Could not look at {}", database, e);
            return null;
        }
        try (Connection connection = open(database)) {
            DatabaseCheck.isEmpty(connection, "main");
            return null;
        } catch (SQLException e) {
            // Anything else, such as a file locked by a virus scanner, is no reason to replace the database.
            int code = e.getErrorCode() & 0xff;
            boolean damaged = code == SQLiteErrorCode.SQLITE_NOTADB.code || code == SQLiteErrorCode.SQLITE_CORRUPT.code;
            log.warn("Could not read {}", database, e);
            return damaged ? Problem.DAMAGED : null;
        }
    }

    private boolean neverHadOne() {
        // A second folder without copies may be on a drive that is away.
        return copies().isEmpty() && state.folder() == null && Files.notExists(sibling(LOG));
    }

    private static Connection open(Path file) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + file);
    }

    private Path sibling(String suffix) {
        return database.resolveSibling(database.getFileName() + suffix);
    }

    private static void delete(Path file) throws IOException {
        Files.deleteIfExists(file);
        for (String suffix : SIDE_FILES) {
            Files.deleteIfExists(Path.of(file + suffix));
        }
    }
}
