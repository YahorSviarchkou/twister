package com.twister.persistence.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.shared.DomainException;
import com.twister.persistence.SqliteTestDatabase;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.StartupRestore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Restores real SQLite files, with the leftovers a crash leaves (tw-docs/adr/0009). */
class DatabaseRestoreTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path temporaryFolder;

    private final Answers app = new Answers();
    private Path data;
    private Path database;
    private Path backups;

    @BeforeEach
    void createDataFolder() throws IOException {
        data = Files.createDirectory(temporaryFolder.resolve("René's Workshop"));
        database = data.resolve("twister.db");
        backups = data.resolve("backups");
    }

    @Test
    void aRestoreOverADatabaseWithALeftoverLogBringsTheCopyBack() throws Exception {
        workshop(database, "before");
        Path copy = copyNow();
        crashWithUncheckpointed("after");
        assertThat(Files.size(sibling("-wal"))).isPositive();

        restore().prepare(copy);
        assertThat(workshopName(sibling(".restore"))).isEqualTo("before");
        restore().beforeOpening();

        assertThat(workshopName(database)).isEqualTo("before");
        assertThat(sibling(".restore")).doesNotExist();
        // The replaced one is whole: with its log it still has the last change.
        Path aside = data.resolve("replaced").resolve("20261225-100000-000");
        assertThat(workshopName(aside.resolve("twister.db"))).isEqualTo("after");
        assertThat(app.asked).isEmpty();
    }

    @Test
    void aRestoreCutOffHalfWayIsFinishedByTheNextStart() throws Exception {
        workshop(database, "before");
        Path copy = copyNow();
        crashWithUncheckpointed("after");
        restore().prepare(copy);
        cutOffAfterMovingTheLog();

        restore().beforeOpening();

        assertThat(workshopName(database)).isEqualTo("before");
        // The log and its database are together again.
        assertThat(fileNames(data.resolve("replaced"))).containsExactly("20261225-100000-000");
        assertThat(workshopName(data.resolve("replaced/20261225-100000-000/twister.db")))
                .isEqualTo("after");
    }

    @Test
    void aLockedDatabaseGetsBackTheLogThatAnEarlierStartHadMoved() throws Exception {
        workshop(database, "before");
        Path copy = copyNow();
        crashWithUncheckpointed("after");
        restore().prepare(copy);
        cutOffAfterMovingTheLog();

        assertThatThrownBy(() -> restoreWithLocked(database).beforeOpening()).isInstanceOf(StartStopped.class);

        restore().beforeOpening();
        assertThat(workshopName(database)).isEqualTo("after");
        assertThat(app.asked).isEmpty();
    }

    @Test
    void aCopyThatCannotTakeThePlaceLeavesTheOldDatabaseWithItsLog() throws Exception {
        workshop(database, "before");
        Path copy = copyNow();
        crashWithUncheckpointed("after");
        restore().prepare(copy);

        assertThatThrownBy(() -> restoreWithLocked(sibling(".restore")).beforeOpening())
                .isInstanceOf(StartStopped.class);

        restore().beforeOpening();
        assertThat(workshopName(database)).isEqualTo("after");
    }

    @Test
    void aDatabaseWithoutTablesCountsAsMissing() throws Exception {
        workshop(database, "kept");
        Path copy = copyNow();
        Files.delete(database);
        execute(database, "PRAGMA user_version = 1");
        assertThat(Files.size(database)).isPositive();
        app.answers.add(Optional.of(copy));

        restore().beforeOpening();

        assertThat(app.asked).containsExactly("MISSING null");
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void aNewerCopyIsRefusedBeforeItTakesThePlaceOfAMissingDatabase() throws Exception {
        workshop(database, "kept");
        Path copy = copyNow();
        Files.delete(database);
        Path newer = temporaryFolder.resolve("newer.db");
        workshop(newer, "future");
        execute(newer, "UPDATE flyway_schema_history SET version = '999' WHERE version = '1'");
        app.answers.add(Optional.of(newer));
        app.answers.add(Optional.of(copy));

        restore().beforeOpening();

        assertThat(app.asked).containsExactly("MISSING null", "MISSING backup.restore.newer");
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void aLogBesideOneOfOurCopiesIsNotPartOfIt() throws Exception {
        workshop(database, "before");
        Path copy = copyNow();
        crashWithUncheckpointed("after");
        Files.copy(sibling("-wal"), Path.of(copy + "-wal"));

        restore().prepare(copy);

        assertThat(workshopName(sibling(".restore"))).isEqualTo("before");
    }

    @Test
    void aMissingDatabaseIsNotReplacedByAnEmptyOneWithoutAQuestion() throws Exception {
        workshop(database, "kept");
        Path copy = copyNow();
        Files.delete(database);
        app.answers.add(Optional.of(copy));

        restore().beforeOpening();

        assertThat(app.asked).containsExactly("MISSING null");
        assertThat(app.offered).extracting(DatabaseCopy::file).containsExactly(copy);
        assertThat(app.offered).extracting(DatabaseCopy::madeAt).containsExactly(CLOCK.instant());
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void theStartIsStoppedBeforeAnythingIsCreated() throws Exception {
        workshop(database, "kept");
        copyNow();
        Files.delete(database);

        // No answer: the user closed the window.
        assertThatThrownBy(() -> restore().beforeOpening()).isInstanceOf(StartStopped.class);

        assertThat(fileNames(data)).containsExactly("backups");
    }

    @Test
    void aSecondFolderOrALogIsATraceOfALostDatabaseToo() throws Exception {
        var state = new BackupState(data.resolve("backup.properties"));
        state.useFolder(temporaryFolder.resolve("unplugged"), null);

        assertThatThrownBy(() -> restore().beforeOpening()).isInstanceOf(StartStopped.class);

        state.useFolder(null, null);
        restore().beforeOpening();
        assertThat(app.asked).hasSize(1);

        Files.writeString(sibling("-wal"), "of the old database");
        app.answers.add(Optional.empty());
        restore().beforeOpening();

        // Starting anew: the old log is out of the way of the new database.
        assertThat(app.asked).hasSize(2);
        assertThat(sibling("-wal")).doesNotExist();
        assertThat(database).doesNotExist();
    }

    @Test
    void aNewInstallationIsNotAsked() {
        restore().beforeOpening();

        assertThat(app.asked).isEmpty();
        assertThat(data).isEmptyDirectory();
    }

    @Test
    void aDamagedDatabaseIsReplacedAndAnUnsuitableAnswerIsAskedAgain() throws Exception {
        workshop(database, "kept");
        Path copy = copyNow();
        Files.writeString(database, "no database at all, but a text long enough to have a header");
        Path text = Files.writeString(temporaryFolder.resolve("letter.db"), "Dear customer");
        app.answers.add(Optional.of(text));
        app.answers.add(Optional.of(copy));

        restore().beforeOpening();

        assertThat(app.asked).containsExactly("DAMAGED null", "DAMAGED backup.restore.damaged");
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void aDatabaseFromAnotherPcComesWithTheChangesInItsLog() throws Exception {
        workshop(database, "this PC");
        Path other = Files.createDirectory(temporaryFolder.resolve("other PC")).resolve("twister.db");
        workshop(other, "old");
        Path taken = Files.createDirectory(temporaryFolder.resolve("stick"));
        try (Connection open = DriverManager.getConnection(SqliteTestDatabase.url(other))) {
            rename(open, "newest");
            for (String suffix : List.of("", "-wal")) {
                Files.copy(Path.of(other + suffix), taken.resolve("twister.db" + suffix));
            }
        }

        restore().prepare(taken.resolve("twister.db"));
        restore().beforeOpening();

        assertThat(workshopName(database)).isEqualTo("newest");
        assertThat(fileNames(data)).containsExactlyInAnyOrder("replaced", "twister.db");
    }

    @Test
    void whatCannotBeRestoredIsRefusedAndChangesNothing() throws Exception {
        workshop(database, "kept");
        Path newer = temporaryFolder.resolve("newer.db");
        workshop(newer, "future");
        execute(newer, "UPDATE flyway_schema_history SET version = '999' WHERE version = '1'");
        Path foreign = temporaryFolder.resolve("foreign.db");
        execute(foreign, "CREATE TABLE songs (title TEXT)");

        assertRefused(newer, "backup.restore.newer");
        assertRefused(foreign, "backup.restore.damaged");
        assertRefused(database, "backup.restore.current");
        assertRefused(temporaryFolder.resolve("nowhere.db"), "backup.restore.missing");

        assertThat(fileNames(data)).containsExactly("twister.db");
        restore().beforeOpening();
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void theOldDatabaseIsOpenedAgainIfItCouldNotBeMovedAside() throws Exception {
        workshop(database, "kept");
        Path copy = copyNow();
        restore().prepare(copy);
        Files.writeString(data.resolve("replaced"), "a file where the folder should be");

        assertThatThrownBy(() -> restore().beforeOpening()).isInstanceOf(StartStopped.class);

        restore().beforeOpening();
        assertThat(workshopName(database)).isEqualTo("kept");
    }

    @Test
    void theCopiesOfBothFoldersAreOfferedOnceEachTheNewestFirst() throws IOException {
        Path drive = Files.createDirectory(temporaryFolder.resolve("drive"));
        new BackupState(data.resolve("backup.properties")).useFolder(drive, null);
        Files.createDirectories(backups);
        for (Path file : List.of(
                backups.resolve("twister-20261224-190000-000-exit.db"),
                drive.resolve("twister-20261224-190000-000-exit.db"),
                drive.resolve("twister-20261225-080000-000-startup.db"),
                backups.resolve("twister-20261001-080000-000-schema-9.db"),
                backups.resolve("notes.txt"))) {
            Files.writeString(file, "x");
        }

        assertThat(restore().copies())
                .extracting(DatabaseCopy::file)
                .containsExactly(
                        drive.resolve("twister-20261225-080000-000-startup.db"),
                        backups.resolve("twister-20261224-190000-000-exit.db"),
                        backups.resolve("twister-20261001-080000-000-schema-9.db"));
    }

    private void assertRefused(Path file, String key) {
        assertThatThrownBy(() -> restore().prepare(file))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo(key));
    }

    private void cutOffAfterMovingTheLog() throws IOException {
        Path replacing = Files.createDirectories(data.resolve("replaced").resolve("unfinished"));
        Files.move(sibling("-wal"), replacing.resolve("twister.db-wal"));
    }

    /** One start while another program, such as a virus scanner, holds a file. */
    private DatabaseRestore restoreWithLocked(Path locked) {
        var properties = properties();
        return new DatabaseRestore(properties, new BackupState(properties.stateFile()), CLOCK, app) {
            @Override
            void move(Path from, Path to) throws IOException {
                if (from.equals(locked)) {
                    throw new IOException("in use");
                }
                super.move(from, to);
            }
        };
    }

    /** As one start of the app wires it. */
    private DatabaseRestore restore() {
        var properties = properties();
        return new DatabaseRestore(properties, new BackupState(properties.stateFile()), CLOCK, app);
    }

    private BackupProperties properties() {
        return new BackupProperties(
                backups, database, data.resolve("backup.properties"), 14, 9, true, true, Duration.ZERO);
    }

    private Path copyNow() {
        var source = new DriverManagerDataSource(SqliteTestDatabase.url(database));
        return ((BackupResult.Copied) new SqliteBackup(source, CLOCK, properties()).create("exit")).file();
    }

    /** Leaves the files as a killed process does: the last change only in the log. */
    private void crashWithUncheckpointed(String name) throws Exception {
        Path crashed = Files.createDirectory(temporaryFolder.resolve("crashed"));
        try (Connection open = DriverManager.getConnection(SqliteTestDatabase.url(database))) {
            rename(open, name);
            for (String suffix : List.of("", "-wal", "-shm")) {
                Files.copy(sibling(suffix), crashed.resolve("twister.db" + suffix));
            }
        }
        for (String suffix : List.of("", "-wal", "-shm")) {
            Files.deleteIfExists(sibling(suffix));
            Files.copy(crashed.resolve("twister.db" + suffix), sibling(suffix));
        }
    }

    private static void workshop(Path file, String name) throws SQLException {
        Flyway.configure()
                .dataSource(new DriverManagerDataSource(SqliteTestDatabase.url(file)))
                .load()
                .migrate();
        execute(file, "INSERT INTO app_meta (key, value) VALUES ('workshop', '" + name + "')");
    }

    private static void rename(Connection connection, String name) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE app_meta SET value = '" + name + "'");
        }
    }

    private static void execute(Path file, String sql) throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file);
                var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static String workshopName(Path file) throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file);
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT value FROM app_meta")) {
            return rows.next() ? rows.getString(1) : null;
        }
    }

    private Path sibling(String suffix) {
        return data.resolve("twister.db" + suffix);
    }

    private static List<String> fileNames(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }

    private static final class StartStopped extends RuntimeException {
        StartStopped(Exception cause) {
            super(cause);
        }
    }

    /** Gives the prepared answers; without one it stops the start. */
    private static final class Answers implements StartupRestore {

        final Deque<Optional<Path>> answers = new ArrayDeque<>();
        final List<String> asked = new ArrayList<>();
        List<DatabaseCopy> offered = List.of();

        @Override
        public Optional<Path> choose(Problem problem, List<DatabaseCopy> copies, String refusedKey) {
            asked.add(problem + " " + refusedKey);
            offered = copies;
            if (answers.isEmpty()) {
                throw new StartStopped(null);
            }
            return answers.remove();
        }

        @Override
        public RuntimeException failed(Exception cause) {
            return new StartStopped(cause);
        }
    }
}
