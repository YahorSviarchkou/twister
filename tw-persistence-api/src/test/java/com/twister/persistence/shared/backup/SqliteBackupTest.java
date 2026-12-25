package com.twister.persistence.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.persistence.SqliteTestDatabase;
import com.twister.workflow.shared.DatabaseNotCopiedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Copies of a real SQLite file in a data folder like a Windows profile folder (tw-docs/adr/0009). */
class SqliteBackupTest {

    @TempDir
    Path temporaryFolder;

    private Path dataFolder;
    private DriverManagerDataSource dataSource;
    private TickingClock clock;

    @BeforeEach
    void createDataFolder() throws IOException {
        dataFolder = Files.createDirectory(temporaryFolder.resolve("René's Workshop"));
        dataSource = new DriverManagerDataSource(SqliteTestDatabase.url(dataFolder.resolve("twister.db")));
        clock = new TickingClock(Instant.parse("2026-12-05T10:00:00Z"));
    }

    @Test
    void copyHoldsTheDataInANewFolder() throws Exception {
        migrate(null);
        execute("INSERT INTO app_meta (key, value) VALUES ('workshop', 'kept')");

        var copy = backup(14).create("manual");

        Path file = dataFolder.resolve("backups").resolve("twister-20261205-100000-000-manual.db");
        assertThat(copy).isEqualTo(new BackupResult.Copied(file));
        assertThat(query(file, "SELECT value FROM app_meta")).containsExactly("kept");
        // Nothing beside it, such as the unfinished file or a journal.
        assertThat(fileNames(dataFolder.resolve("backups"))).containsExactly("twister-20261205-100000-000-manual.db");
    }

    @Test
    void keepsOnlyTheNewestCopies() throws IOException {
        migrate(null);
        Path backups = Files.createDirectories(dataFolder.resolve("backups"));
        Files.writeString(backups.resolve("notes.txt"), "mine");
        Files.writeString(backups.resolve("other.db"), "mine");
        Files.writeString(backups.resolve("twister-old-pc.db"), "mine");
        SqliteBackup backup = backup(2);

        backup.create("first");
        backup.create("second");
        backup.create("third");

        assertThat(fileNames(backups))
                .containsExactlyInAnyOrder(
                        "notes.txt",
                        "other.db",
                        "twister-old-pc.db",
                        "twister-20261205-100001-000-second.db",
                        "twister-20261205-100002-000-third.db");
    }

    @Test
    void emptyDatabaseIsNotCopied() {
        assertThat(backup(14).create("startup")).isInstanceOf(BackupResult.NothingToCopy.class);
        assertThat(dataFolder.resolve("backups")).doesNotExist();
    }

    @Test
    void aFailedCopyDoesNotStopAnOrdinaryStart() throws IOException {
        migrate(null);
        Files.writeString(dataFolder.resolve("backups"), "a file where the folder should be");

        assertThat(backup(14).create("startup")).isInstanceOf(BackupResult.Failed.class);
        assertThatCode(() -> beforeMigration(14).migrate(flyway(null))).doesNotThrowAnyException();
    }

    @Test
    void aPendingMigrationDoesNotRunAfterAFailedCopy() throws Exception {
        migrate("4");
        Files.writeString(dataFolder.resolve("backups"), "a file where the folder should be");

        assertThatThrownBy(() -> beforeMigration(14).migrate(flyway(null)))
                .isInstanceOfSatisfying(
                        DatabaseNotCopiedException.class,
                        failure -> assertThat(failure.directory()).isEqualTo(dataFolder.resolve("backups")));

        assertThat(tables(dataFolder.resolve("twister.db"))).doesNotContain("repair_orders");
    }

    @Test
    void aNewInstallationMigratesEvenIfItCouldNotBeCopied() throws Exception {
        Files.writeString(dataFolder.resolve("backups"), "a file where the folder should be");

        beforeMigration(14).migrate(flyway(null));

        assertThat(tables(dataFolder.resolve("twister.db"))).contains("repair_orders");
    }

    @Test
    void aCopyThatFailsTheChecksIsNotKept() throws Exception {
        migrate("4");
        execute("PRAGMA foreign_keys = OFF; CREATE TABLE lost (vehicle TEXT REFERENCES vehicles (id)) STRICT;"
                + " INSERT INTO lost VALUES ('nobody')");

        assertThat(backup(14).create("daily"))
                .isInstanceOfSatisfying(
                        BackupResult.Failed.class,
                        failed -> assertThat(failed.cause()).hasMessageContaining("a row of lost"));
        assertThat(dataFolder.resolve("backups")).isEmptyDirectory();

        execute("DROP TABLE lost; CREATE TABLE never (yes INTEGER CHECK (yes = 1)) STRICT;"
                + " PRAGMA ignore_check_constraints = ON; INSERT INTO never VALUES (0)");

        assertThat(backup(14).create("daily"))
                .isInstanceOfSatisfying(
                        BackupResult.Failed.class,
                        failed -> assertThat(failed.cause()).hasMessageContaining("damaged"));
        assertThat(dataFolder.resolve("backups")).isEmptyDirectory();
    }

    @Test
    void theNewCopyStaysAfterTheClockWasSetBack() throws IOException {
        migrate(null);
        Path backups = Files.createDirectories(dataFolder.resolve("backups"));
        Files.writeString(backups.resolve("twister-20270101-100000-000-schema-12.db"), "from the future");
        Files.writeString(backups.resolve("twister-20270101-100000-000-exit.db"), "from the future");

        assertThat(backup(1).createBeforeMigration("12"))
                .isInstanceOfSatisfying(
                        BackupResult.Copied.class,
                        copy -> assertThat(copy.file()).exists());
        assertThat(backup(1).create("daily"))
                .isInstanceOfSatisfying(
                        BackupResult.Copied.class,
                        copy -> assertThat(copy.file()).exists());
    }

    @Test
    void whatACrashLeftOfACopyIsRemoved() throws IOException {
        migrate(null);
        Path backups = Files.createDirectories(dataFolder.resolve("backups"));
        Files.writeString(backups.resolve("twister-20261204-100000-000-daily.db.part"), "half");
        Files.writeString(backups.resolve("video.part"), "mine");

        backup(14).create("startup");

        assertThat(fileNames(backups))
                .containsExactlyInAnyOrder("twister-20261205-100000-000-startup.db", "video.part");
    }

    @Test
    void theNewestCopyOfTheLastThreeSchemasSurvivesTheRotation() throws IOException {
        migrate(null);
        SqliteBackup backup = backup(1);

        for (String schema : List.of("9", "10", "11", "12", "12")) {
            backup.createBeforeMigration(schema);
        }
        backup.create("daily");
        backup.create("exit");

        assertThat(fileNames(dataFolder.resolve("backups")))
                .containsExactlyInAnyOrder(
                        "twister-20261205-100001-000-schema-10.db",
                        "twister-20261205-100002-000-schema-11.db",
                        "twister-20261205-100004-000-schema-12.db",
                        "twister-20261205-100006-000-exit.db");
    }

    @Test
    void copyIsTakenBeforeTheMigrations() throws SQLException {
        migrate("4");

        beforeMigration(14).migrate(flyway(null));

        Path copy = dataFolder.resolve("backups").resolve("twister-20261205-100000-000-schema-4.db");
        assertThat(tables(copy)).contains("vehicles").doesNotContain("repair_orders");
        assertThat(tables(dataFolder.resolve("twister.db"))).contains("repair_orders");
    }

    @Test
    void scheduleCopiesOnceMoreWhenTheAppCloses() throws IOException {
        migrate(null);
        var properties = new BackupProperties(dataFolder.resolve("backups"), 14, true, true, Duration.ZERO);
        var schedule = new BackupSchedule(new SqliteBackup(dataSource, clock, properties), properties);

        schedule.start();
        schedule.stop();

        assertThat(schedule.isRunning()).isFalse();
        assertThat(fileNames(dataFolder.resolve("backups"))).containsExactly("twister-20261205-100000-000-exit.db");
    }

    private SqliteBackup backup(int keep) {
        return new SqliteBackup(dataSource, clock, properties(keep));
    }

    private BackupBeforeMigration beforeMigration(int keep) {
        return new BackupBeforeMigration(backup(keep), properties(keep), failure -> failure);
    }

    private BackupProperties properties(int keep) {
        return new BackupProperties(dataFolder.resolve("backups"), keep, true, true, Duration.ofHours(24));
    }

    private void migrate(String target) {
        flyway(target).migrate();
    }

    private Flyway flyway(String target) {
        var configuration = Flyway.configure().dataSource(dataSource);
        return (target == null ? configuration : configuration.target(target)).load();
    }

    private void execute(String sql) throws SQLException {
        try (var connection = dataSource.getConnection();
                var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static List<String> tables(Path file) throws SQLException {
        return query(file, "SELECT name FROM sqlite_schema WHERE type = 'table'");
    }

    private static List<String> query(Path file, String sql) throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file);
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            var values = new ArrayList<String>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        }
    }

    private static List<String> fileNames(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }

    /** Moves one second ahead on every reading, so each copy gets its own name. */
    private static final class TickingClock extends Clock {

        private Instant now;

        TickingClock(Instant start) {
            now = start;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            Instant current = now;
            now = now.plusSeconds(1);
            return current;
        }
    }
}
