package com.twister.persistence.shared.backup;

import com.twister.domain.shared.DomainException;
import com.twister.persistence.shared.migration.NewerDatabaseCheck;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.DatabaseRestores;
import com.twister.workflow.backup.StartupRestore;
import com.twister.workflow.backup.StartupRestore.Problem;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.SQLiteErrorCode;

/**
 * Puts a copy in the place of the database, before the data source opens it (tw-docs/adr/0009).
 *
 * <p>A checked copy waits beside the database as {@code twister.db.restore}; that file is the whole request. The next
 * start moves the database aside <em>together with</em> its {@code -wal} and {@code -shm} files, as SQLite would
 * otherwise replay the log of the old database over the restored one, and renames the waiting file last. The files wait
 * in one fixed folder until all is done, so that a start that is cut off in between is finished, or taken back, by the
 * next one with nothing left behind. What was replaced is kept in the {@code replaced} folder.
 */
class DatabaseRestore implements DatabaseRestores {

    static final String REPLACED = "replaced";
    static final String READY = ".restore";

    /** In {@link #REPLACED}, the files of the database that is being replaced right now. */
    static final String REPLACING = "unfinished";

    private static final Logger log = LoggerFactory.getLogger(DatabaseRestore.class);

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final String LOG = "-wal";
    // A drive that hangs must not keep the user from the copies on this PC.
    private static final Duration SECOND_FOLDER_ANSWERS = Duration.ofSeconds(5);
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
        // Only its new name was missing when the last replacement was cut off.
        nameReplaced();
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
                nameReplaced();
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
        Map<BackupName, Path> found = new LinkedHashMap<>(copiesIn(backups));
        Path second = state.folder();
        if (second != null) {
            var listing = new FutureTask<>(() -> copiesIn(second));
            Thread.ofPlatform().daemon().name("twister-list-copies").start(listing);
            try {
                listing.get(SECOND_FOLDER_ANSWERS.toMillis(), TimeUnit.MILLISECONDS)
                        .forEach(found::putIfAbsent);
            } catch (TimeoutException | ExecutionException e) {
                log.warn("Could not list the copies in {}", second, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        ZoneId zone = clock.getZone();
        return found.entrySet().stream()
                .sorted(Map.Entry.<BackupName, Path>comparingByKey(Comparator.reverseOrder()))
                .map(copy -> new DatabaseCopy(
                        copy.getValue(), copy.getKey().at().atZone(zone).toInstant()))
                .toList();
    }

    private static Map<BackupName, Path> copiesIn(Path directory) {
        Map<BackupName, Path> found = new LinkedHashMap<>();
        if (directory == null || !Files.isDirectory(directory)) {
            return found;
        }
        try {
            var folder = new BackupFolder(directory, null);
            folder.copies().forEach(copy -> found.put(copy, folder.file(copy)));
        } catch (IOException | RuntimeException e) {
            log.warn("Could not list the copies in {}", directory, e);
        }
        return found;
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
            // A database taken from another PC as it was left there: its last changes are in the log beside it. Our own
            // copies are whole, a log beside one is not theirs.
            Path itsLog = file.resolveSibling(file.getFileName() + LOG);
            boolean ours = BackupName.parse(file.getFileName().toString()).isPresent();
            if (!ours && Files.exists(itsLog)) {
                Files.copy(itsLog, Path.of(unfinished + LOG));
                requireUnchanged(itsLog, Path.of(unfinished + LOG));
            }
            // A program that has it open may have moved changes from the log to the file between the two copies.
            requireUnchanged(file, unfinished);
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

    private static void requireUnchanged(Path source, Path copied) throws IOException {
        if (Files.mismatch(source, copied) != -1) {
            log.warn("{} changed while it was copied", source);
            throw new DomainException("backup.restore.inUse");
        }
    }

    private static void requireRestorable(Path file) {
        // Closing the only connection also merges the log into the file and deletes it.
        try (Connection connection = open(file)) {
            DatabaseCheck.require(connection, "main");
        } catch (SQLException e) {
            log.warn("{} cannot be restored", file, e);
            throw new DomainException("backup.restore.damaged");
        }
        try {
            var flyway = Flyway.configure().dataSource(url(file), null, null).load();
            // Before it is in place: the start would refuse it there, and not ask for another copy any more.
            if (NewerDatabaseCheck.newerThanThisBuild(flyway).isPresent()) {
                throw new DomainException("backup.restore.newer");
            }
            if (flyway.info().applied().length == 0) {
                log.warn("{} has no applied migration, so it is not ours", file);
                throw new DomainException("backup.restore.damaged");
            }
        } catch (FlywayException e) {
            log.warn("Could not read the schema version of {}", file, e);
            throw new DomainException("backup.restore.damaged");
        }
        if (Files.exists(Path.of(file + LOG))) {
            log.warn("The log of {} could not be merged into it", file);
            throw new DomainException("backup.restore.damaged");
        }
    }

    private void replace() {
        setAsideOrFail();
        try {
            move(ready, database);
        } catch (IOException e) {
            throw takeBack(e);
        }
        log.info("The database was replaced by the prepared copy");
        nameReplaced();
    }

    /** Moves the database and its side files away together, or puts back what was moved and stops the start. */
    private void setAsideOrFail() {
        Path replacing = replacing();
        try {
            if (files().anyMatch(file -> Files.exists(file) && Files.exists(replacing.resolve(file.getFileName())))) {
                // Those there belong to another database.
                nameReplaced();
            }
            for (Path file : files().filter(Files::exists).toList()) {
                Files.createDirectories(replacing);
                Path target = replacing.resolve(file.getFileName());
                if (Files.exists(target)) {
                    throw new FileAlreadyExistsException(target.toString());
                }
                move(file, target);
            }
        } catch (IOException e) {
            throw takeBack(e);
        }
    }

    /** Also what an earlier start had moved before it was cut off. */
    private RuntimeException takeBack(IOException cause) {
        boolean complete = true;
        for (Path file : files().toList()) {
            Path moved = replacing().resolve(file.getFileName());
            if (Files.notExists(moved)) {
                continue;
            }
            try {
                if (Files.exists(file)) {
                    throw new FileAlreadyExistsException(file.toString());
                }
                move(moved, file);
            } catch (IOException e) {
                log.error("Could not move {} back to {}", moved, file, e);
                complete = false;
            }
        }
        // Otherwise the copy keeps waiting, and the next start tries again.
        if (complete) {
            forgetPrepared();
        }
        return app.failed(cause);
    }

    private void nameReplaced() {
        Path replacing = replacing();
        if (Files.notExists(replacing)) {
            return;
        }
        Path named = replacing.resolveSibling(STAMP.format(clock.instant().atZone(clock.getZone())));
        try {
            Files.move(replacing, named, StandardCopyOption.ATOMIC_MOVE);
            log.info("The files of the replaced database are in {}", named);
        } catch (IOException e) {
            // The next start does it.
            log.warn("Could not rename {} to {}", replacing, named, e);
        }
    }

    /** Never over an existing file; a seam for tests of a locked one. */
    void move(Path from, Path to) throws IOException {
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
    }

    /** The database last, so that it is not left without its log. */
    private Stream<Path> files() {
        return Stream.concat(SIDE_FILES.stream().map(this::sibling), Stream.of(database));
    }

    private Path replacing() {
        return database.resolveSibling(REPLACED).resolve(REPLACING);
    }

    // The old database is whole again, so the next start opens it instead of failing the same way.
    private void forgetPrepared() {
        try {
            Files.deleteIfExists(ready);
            Files.deleteIfExists(replacing());
        } catch (IOException e) {
            log.warn("Could not clean up after the restore that failed", e);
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
            // One without tables would become a new workshop just as a missing one.
            return DatabaseCheck.isEmpty(connection, "main") ? Problem.MISSING : null;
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
        return state.folder() == null && copies().isEmpty() && !hasLog();
    }

    // An empty one is left by a first start that was cut off.
    private boolean hasLog() {
        try {
            return Files.size(sibling(LOG)) > 0;
        } catch (NoSuchFileException e) {
            return false;
        } catch (IOException e) {
            log.warn("Could not look at {}", sibling(LOG), e);
            return true;
        }
    }

    private static Connection open(Path file) throws SQLException {
        return DriverManager.getConnection(url(file));
    }

    private static String url(Path file) {
        return "jdbc:sqlite:" + file;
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
