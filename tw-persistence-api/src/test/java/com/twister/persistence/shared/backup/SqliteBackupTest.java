package com.twister.persistence.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.persistence.SqliteTestDatabase;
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
    void copyHoldsTheDataInANewFolder() throws SQLException {
        migrate(null);
        execute("INSERT INTO app_meta (key, value) VALUES ('workshop', 'kept')");

        var copy = backup(14).create("manual");

        assertThat(copy).hasValueSatisfying(file -> {
            assertThat(file.getParent()).isEqualTo(dataFolder.resolve("backups"));
            assertThat(file.getFileName()).hasToString("twister-20261205-100000-000-manual.db");
        });
        assertThat(query(copy.orElseThrow(), "SELECT value FROM app_meta")).containsExactly("kept");
    }

    @Test
    void keepsOnlyTheNewestCopies() throws IOException {
        migrate(null);
        Path backups = Files.createDirectories(dataFolder.resolve("backups"));
        Files.writeString(backups.resolve("notes.txt"), "mine");
        Files.writeString(backups.resolve("other.db"), "mine");
        SqliteBackup backup = backup(2);

        backup.create("first");
        backup.create("second");
        backup.create("third");

        assertThat(fileNames(backups))
                .containsExactlyInAnyOrder(
                        "notes.txt",
                        "other.db",
                        "twister-20261205-100001-000-second.db",
                        "twister-20261205-100002-000-third.db");
    }

    @Test
    void emptyDatabaseIsNotCopied() {
        assertThat(backup(14).create("startup")).isEmpty();
        assertThat(dataFolder.resolve("backups")).isEmptyDirectory();
    }

    @Test
    void failedCopyDoesNotStopTheApp() throws IOException {
        migrate(null);
        Files.writeString(dataFolder.resolve("backups"), "a file where the folder should be");

        assertThat(backup(14).create("startup")).isEmpty();
    }

    @Test
    void copyIsTakenBeforeTheMigrations() throws SQLException {
        migrate("4");

        new BackupBeforeMigration(backup(14), true).migrate(flyway(null));

        Path copy = dataFolder.resolve("backups").resolve("twister-20261205-100000-000-startup.db");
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
        return new SqliteBackup(
                dataSource,
                clock,
                new BackupProperties(dataFolder.resolve("backups"), keep, true, true, Duration.ofHours(24)));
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
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file + "?transaction_mode=IMMEDIATE");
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
