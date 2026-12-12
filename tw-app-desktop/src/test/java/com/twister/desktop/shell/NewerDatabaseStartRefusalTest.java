package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.fx.javafx.StartRefusedException;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** The assembled app on a database that a newer version has migrated (tw-docs/adr/0009). */
class NewerDatabaseStartRefusalTest {

    @TempDir
    Path dataFolder;

    @Test
    void theStartIsRefusedInTheSelectedLanguageBeforeTheDatabaseIsCopiedOrChanged() throws SQLException {
        execute("""
                CREATE TABLE flyway_schema_history (
                    installed_rank INT NOT NULL PRIMARY KEY, version VARCHAR(50), description VARCHAR(200) NOT NULL,
                    type VARCHAR(20) NOT NULL, script VARCHAR(1000) NOT NULL, checksum INT,
                    installed_by VARCHAR(100) NOT NULL,
                    installed_on TEXT NOT NULL DEFAULT (strftime('%Y-%m-%d %H:%M:%f','now')),
                    execution_time INT NOT NULL, success BOOLEAN NOT NULL)
                """);
        execute("""
                INSERT INTO flyway_schema_history
                    (installed_rank, version, description, type, script, checksum, installed_by, execution_time,
                     success)
                VALUES (1, '999', 'from the future', 'SQL', 'V999__from_the_future.sql', 1, 'twister', 1, 1)
                """);

        assertThatThrownBy(() -> new SpringApplicationBuilder(TwisterDesktopApplication.class)
                        .web(WebApplicationType.NONE)
                        .run(
                                "--twister.data-dir=" + dataFolder,
                                "--twister.javafx.locale=ru_RU",
                                // Not in the temporary folder, which the log would keep open on Windows.
                                "--logging.file.name=build/test-data/newer-database/twister.log"))
                .satisfies(failure -> {
                    StartRefusedException refused = refusal(failure);
                    assertThat(refused.title()).isEqualTo("Twister");
                    assertThat(refused.getMessage())
                            .startsWith("Эта база данных создана более новой версией Twister. Обновите приложение.")
                            .containsPattern("База данных: 999, это приложение знает версии до \\d+\\.");
                });

        assertThat(query("SELECT version FROM flyway_schema_history")).containsExactly("999");
        assertThat(query("SELECT name FROM sqlite_schema WHERE type = 'table'"))
                .containsExactly("flyway_schema_history");
        assertThat(dataFolder.resolve("backups")).doesNotExist();
    }

    private static StartRefusedException refusal(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof StartRefusedException refused) {
                return refused;
            }
        }
        throw new AssertionError("Not refused", failure);
    }

    private String url() {
        return "jdbc:sqlite:" + dataFolder.resolve("twister.db");
    }

    private void execute(String sql) throws SQLException {
        try (var connection = DriverManager.getConnection(url());
                var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private List<String> query(String sql) throws SQLException {
        try (var connection = DriverManager.getConnection(url());
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            var values = new ArrayList<String>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        }
    }
}
