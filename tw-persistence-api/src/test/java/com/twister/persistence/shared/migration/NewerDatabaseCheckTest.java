package com.twister.persistence.shared.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.persistence.SqliteTestDatabase;
import com.twister.persistence.shared.backup.BackupBeforeMigration;
import com.twister.persistence.shared.backup.BackupProperties;
import com.twister.persistence.shared.backup.SqliteBackup;
import com.twister.workflow.shared.NewerDatabaseException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** The check with the copy and the production migrations on a real SQLite file (tw-docs/adr/0009). */
class NewerDatabaseCheckTest {

    @TempDir
    Path dataFolder;

    private Path database;
    private Path backups;
    private DriverManagerDataSource dataSource;
    private NewerDatabaseCheck strategy;

    @BeforeEach
    void createStrategy() {
        database = dataFolder.resolve("twister.db");
        backups = dataFolder.resolve("backups");
        dataSource = new DriverManagerDataSource(SqliteTestDatabase.url(database));
        var properties = new BackupProperties(backups, null, null, 14, 9, true, true, Duration.ofHours(24));
        var backup = new SqliteBackup(
                dataSource, Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC), properties);
        strategy = new NewerDatabaseCheck(
                new BackupBeforeMigration(backup, properties, failure -> failure), newer -> newer);
    }

    @Test
    void aDatabaseFromANewerBuildIsRefusedAndLeftAsItWas() throws Exception {
        flyway().migrate();
        String known = flyway().info().current().getVersion().getVersion();
        execute("""
                INSERT INTO flyway_schema_history
                    (installed_rank, version, description, type, script, checksum, installed_by, execution_time,
                     success)
                VALUES (1000, '999', 'from the future', 'SQL', 'V999__from_the_future.sql', 1, 'twister', 1, 1)
                """);
        byte[] before = Files.readAllBytes(database);
        List<String> history = history();

        assertThatThrownBy(() -> strategy.migrate(flyway()))
                .isInstanceOfSatisfying(NewerDatabaseException.class, newer -> {
                    assertThat(newer.databaseVersion()).isEqualTo("999");
                    assertThat(newer.knownVersion()).isEqualTo(known);
                });

        assertThat(history()).isEqualTo(history);
        assertThat(Files.readAllBytes(database)).isEqualTo(before);
        assertThat(backups).doesNotExist();
    }

    @Test
    void theRefusalComesFromTheApp() throws SQLException {
        flyway().migrate();
        execute("""
                INSERT INTO flyway_schema_history
                    (installed_rank, version, description, type, script, checksum, installed_by, execution_time,
                     success)
                VALUES (1000, '999', 'failed in the future', 'SQL', 'V999__x.sql', 1, 'twister', 1, 0)
                """);
        var refusing = new NewerDatabaseCheck(Flyway::migrate, newer -> new IllegalStateException("update", newer));

        assertThatThrownBy(() -> refusing.migrate(flyway()))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(NewerDatabaseException.class);
    }

    @Test
    void aDatabaseOfThisBuildStartsWithACopyAndNothingToMigrate() throws SQLException {
        flyway().migrate();
        List<String> history = history();

        strategy.migrate(flyway());

        assertThat(history()).isEqualTo(history);
        assertThat(backups.resolve("twister-20261212-100000-000-startup.db")).exists();
    }

    @Test
    void anOlderDatabaseIsCopiedAndMigrated() throws SQLException {
        Flyway.configure().dataSource(dataSource).target("12").load().migrate();

        strategy.migrate(flyway());

        assertThat(flyway().info().pending()).isEmpty();
        assertThat(history()).hasSizeGreaterThan(12);
        assertThat(backups.resolve("twister-20261212-100000-000-schema-12.db")).exists();
    }

    @Test
    void anEmptyDatabaseIsMigrated() throws SQLException {
        strategy.migrate(flyway());

        assertThat(flyway().info().pending()).isEmpty();
        assertThat(history()).isNotEmpty();
    }

    private Flyway flyway() {
        return Flyway.configure().dataSource(dataSource).load();
    }

    private void execute(String sql) throws SQLException {
        try (var connection = dataSource.getConnection();
                var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private List<String> history() throws SQLException {
        try (var connection = dataSource.getConnection();
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT installed_rank || ':' || version || ':' || success"
                        + " FROM flyway_schema_history ORDER BY installed_rank")) {
            var values = new ArrayList<String>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        }
    }
}
