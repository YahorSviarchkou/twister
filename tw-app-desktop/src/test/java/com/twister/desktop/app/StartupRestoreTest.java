package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.fx.javafx.StartRefusedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** The assembled app when the database is gone but its copies are there (tw-docs/adr/0009). */
class StartupRestoreTest {

    @TempDir
    Path dataFolder;

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void theStartAsksBeforeItCreatesAnythingAndGoesOnWithTheChosenCopy() throws Exception {
        start().close();
        execute("INSERT INTO app_meta (key, value) VALUES ('workshop', 'kept')");
        start().close();
        Files.delete(database());

        CompletableFuture<Void> answered = answer("quit");
        assertThatThrownBy(this::start).satisfies(failure -> {
            Throwable cause = failure;
            while (cause != null && !(cause instanceof StartRefusedException)) {
                cause = cause.getCause();
            }
            // Nothing more to tell someone who chose to quit.
            assertThat(cause).as("refusal in %s", failure).isNotNull().hasMessage("");
        });
        answered.get(10, TimeUnit.SECONDS);
        assertThat(database()).doesNotExist();

        answered = answer("restore");
        try (var context = start()) {
            answered.get(10, TimeUnit.SECONDS);
            assertThat(context.isRunning()).isTrue();
        }
        assertThat(workshopName()).isEqualTo("kept");
    }

    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(TwisterDesktopApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--twister.data-dir=" + dataFolder,
                        // Not in the temporary folder, which the log would keep open on Windows.
                        "--logging.file.name=build/test-data/startup-restore/twister.log");
    }

    /** Presses the button once the window asks; the start waits for it on the thread of the test. */
    private static CompletableFuture<Void> answer(String button) {
        return CompletableFuture.runAsync(() -> {
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
                while (System.nanoTime() < deadline) {
                    boolean pressed = call(() -> {
                        for (Window window : List.copyOf(Window.getWindows())) {
                            Parent root = window.getScene() == null
                                    ? null
                                    : window.getScene().getRoot();
                            if (root != null && "startupRestore".equals(root.getId())) {
                                ((Button) root.lookup("#" + button)).fire();
                                return true;
                            }
                        }
                        return false;
                    });
                    if (pressed) {
                        return;
                    }
                    Thread.sleep(50);
                }
                throw new AssertionError("The window did not ask");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static <T> T call(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private Path database() {
        return dataFolder.resolve("twister.db");
    }

    private void execute(String sql) throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database());
                var statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private String workshopName() throws SQLException {
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database());
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT value FROM app_meta WHERE key = 'workshop'")) {
            return rows.next() ? rows.getString(1) : null;
        }
    }
}
