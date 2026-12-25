package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.fx.javafx.StartRefusedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** The assembled app with data to migrate and no room for the copy (tw-docs/adr/0009). */
class DatabaseNotCopiedStartRefusalTest {

    @TempDir
    Path dataFolder;

    @Test
    void theStartIsRefusedInTheSelectedLanguageAndNothingIsMigrated() throws SQLException, IOException {
        try (var connection = DriverManager.getConnection(url());
                var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE orders_of_the_season (number TEXT)");
        }
        Files.writeString(dataFolder.resolve("backups"), "a file where the folder should be");

        assertThatThrownBy(() -> new SpringApplicationBuilder(TwisterDesktopApplication.class)
                        .web(WebApplicationType.NONE)
                        .run(
                                "--twister.data-dir=" + dataFolder,
                                "--twister.javafx.locale=ru_RU",
                                // Not in the temporary folder, which the log would keep open on Windows.
                                "--logging.file.name=build/test-data/not-copied/twister.log"))
                .satisfies(failure -> {
                    Throwable cause = failure;
                    while (cause != null && !(cause instanceof StartRefusedException)) {
                        cause = cause.getCause();
                    }
                    assertThat(cause).as("refusal in %s", failure).isNotNull();
                    assertThat(cause.getMessage())
                            .contains("Ваши данные не изменились")
                            .endsWith(dataFolder.toRealPath().resolve("backups").toString());
                });

        try (var connection = DriverManager.getConnection(url());
                var statement = connection.createStatement();
                var tables = statement.executeQuery("SELECT group_concat(name) FROM sqlite_schema")) {
            assertThat(tables.next()).isTrue();
            assertThat(tables.getString(1)).isEqualTo("orders_of_the_season");
        }
    }

    private String url() {
        return "jdbc:sqlite:" + dataFolder.resolve("twister.db");
    }
}
