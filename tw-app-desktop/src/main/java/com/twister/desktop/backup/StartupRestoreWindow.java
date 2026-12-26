package com.twister.desktop.backup;

import com.twister.fx.javafx.StartRefusedException;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.StartupRestore;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.springframework.stereotype.Component;

/**
 * Asks for a copy while the application starts and the database is missing or damaged (tw-docs/adr/0009). The start
 * waits on its own thread. The window is built here and not from a view: loading one asks the context for beans, which
 * is still creating them on the thread that waits.
 */
@Component
class StartupRestoreWindow implements StartupRestore {

    private enum Answer {
        RESTORE,
        EMPTY,
        QUIT
    }

    private final FxMessages messages;
    private final ThemeManager themes;
    private final Clock clock;

    StartupRestoreWindow(FxMessages messages, ThemeManager themes, Clock clock) {
        this.messages = messages;
        this.themes = themes;
        this.clock = clock;
    }

    @Override
    public Optional<Path> choose(Problem problem, List<DatabaseCopy> copies, String refusedKey) {
        var question = new FutureTask<>(() -> ask(problem, copies, refusedKey));
        try {
            Platform.runLater(question);
            return question.get();
        } catch (IllegalStateException e) {
            // No toolkit to ask with.
            throw refused(messages.get("startup.restore." + problem), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw refused("", e);
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException failure ? failure : new IllegalStateException(e.getCause());
        }
    }

    @Override
    public RuntimeException failed(Exception cause) {
        return refused(messages.get("startup.restore.failed"), cause);
    }

    private Optional<Path> ask(Problem problem, List<DatabaseCopy> copies, String refusedKey) {
        themes.apply();
        var stage = new Stage();
        var list = new CopiesList(messages, clock.getZone());
        list.show(copies);
        Answer[] answer = {Answer.QUIT};

        var restore = button("restore", "startup.restore.confirm", stage, answer, Answer.RESTORE);
        restore.setDefaultButton(true);
        restore.getStyleClass().add("accent");
        restore.disableProperty().bind(list.selected().isNull());
        var quit = button("quit", "startup.restore.quit", stage, answer, Answer.QUIT);
        quit.setCancelButton(true);
        var buttons = new HBox(8, restore, quit);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        var root = new VBox(12, CopiesList.wrapped(messages.get("startup.restore." + problem)), list);
        root.getStyleClass().addAll("tw-dialog", "tw-startup-restore");
        root.setId("startupRestore");
        if (refusedKey != null) {
            var error = CopiesList.wrapped(messages.get(refusedKey));
            error.getStyleClass().add("tw-error");
            root.getChildren().add(error);
        }
        root.getChildren().add(buttons);
        if (problem == Problem.MISSING) {
            // Apart from the others, as it leaves everything behind.
            root.getChildren().add(CopiesList.wrapped(messages.get("startup.restore.empty.hint")));
            root.getChildren().add(button("empty", "startup.restore.empty", stage, answer, Answer.EMPTY));
        }

        var scene = new Scene(root);
        themes.style(scene);
        stage.setTitle(messages.get("shell.title"));
        stage.setScene(scene);
        stage.setResizable(false);
        // The splash window has no owner either and would cover it.
        stage.setAlwaysOnTop(true);
        stage.showAndWait();
        return switch (answer[0]) {
            case RESTORE -> Optional.of(list.selected().get().file());
            case EMPTY -> Optional.empty();
            // The user knows why it does not start.
            case QUIT -> throw refused("", null);
        };
    }

    private Button button(String id, String key, Stage stage, Answer[] answer, Answer meaning) {
        var button = new Button(messages.get(key));
        button.setId(id);
        button.setMinWidth(Button.USE_PREF_SIZE);
        button.setOnAction(event -> {
            answer[0] = meaning;
            stage.hide();
        });
        return button;
    }

    private StartRefusedException refused(String message, Exception cause) {
        return new StartRefusedException(messages.get("shell.title"), message, cause);
    }
}
