package com.twister.fx.javafx.dialog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.twister.fx.javafx.error.LogLocation;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.testing.Fx;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.theme.ThemeMode;
import com.twister.fx.javafx.view.View;
import com.twister.fx.javafx.view.ViewLoader;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class DialogsTest {

    private static final String INFO_TITLE = "javafx.dialog.info.title";

    private static final Path LOG_FILE = Path.of("logs", "app.log");

    private final ViewLoader views = mock(ViewLoader.class);
    private final Dialogs dialogs =
            new Dialogs(messages(), views, new ThemeManager(ThemeMode.LIGHT), new LogLocation(LOG_FILE));

    @BeforeAll
    static void startToolkit() throws Exception {
        Fx.start();
    }

    @AfterEach
    void hideWindows() throws Exception {
        Fx.hideAllWindows();
    }

    @Test
    void anOwnedModalUsesUtilityStyle() throws Exception {
        var owner = showOwner();
        var view = Fx.call(() -> new View<>(new Pane(), new Object()));
        when(views.load(Object.class)).thenReturn(view);

        assertStyle(() -> dialogs.showModal(Object.class, INFO_TITLE, controller -> {}), owner, StageStyle.UTILITY);
    }

    @Test
    void anOwnedAlertUsesUtilityStyle() throws Exception {
        assertStyle(() -> dialogs.info(INFO_TITLE), showOwner(), StageStyle.UTILITY);
    }

    @Test
    void anOwnerlessAlertKeepsDecoratedStyle() throws Exception {
        assertStyle(() -> dialogs.info(INFO_TITLE), null, StageStyle.DECORATED);
    }

    @Test
    void aQuestionReturnsTheChosenAnswerAndNothingForCancel() throws Exception {
        assertThat(answer("javafx.dialog.error.title")).contains("javafx.dialog.error.title");
        assertThat(answer("javafx.dialog.warning.title")).contains("javafx.dialog.warning.title");
        assertThat(answer("javafx.dialog.cancel")).isEmpty();
    }

    @Test
    void anUnexpectedErrorSaysWhereTheLogIs() throws Exception {
        Platform.runLater(dialogs::unexpectedError);

        Fx.run(() -> {
            var pane = (DialogPane) Window.getWindows().getFirst().getScene().getRoot();
            assertThat(pane.getContentText()).contains(LOG_FILE.toString());
            assertThat(pane.getButtonTypes())
                    .extracting(ButtonType::getText)
                    .containsExactly(
                            messages().get("javafx.dialog.close"), messages().get("javafx.log.open"));
        });
    }

    /** Asks with the titles of an error and a warning as the answers and presses the button with this text. */
    private Optional<String> answer(String pressedKey) throws Exception {
        var asked = new FutureTask<>(
                () -> dialogs.choose(INFO_TITLE, "javafx.dialog.error.title", "javafx.dialog.warning.title"));
        Platform.runLater(asked);
        Fx.run(() -> {
            var pane = (DialogPane) Window.getWindows().getFirst().getScene().getRoot();
            pane.getButtonTypes().stream()
                    .filter(type -> type.getText().equals(messages().get(pressedKey)))
                    .forEach(type -> ((Button) pane.lookupButton(type)).fire());
        });
        return asked.get(10, TimeUnit.SECONDS);
    }

    private static Stage showOwner() throws Exception {
        return Fx.call(() -> {
            var owner = new Stage();
            owner.show();
            return owner;
        });
    }

    private static void assertStyle(Runnable show, Stage owner, StageStyle style) throws Exception {
        var shown = new FutureTask<>(show, null);
        Platform.runLater(shown);
        Fx.run(() -> {
            var windows = Window.getWindows().stream()
                    .filter(window -> window != owner)
                    .toList();
            assertThat(windows).singleElement().isInstanceOfSatisfying(Stage.class, dialog -> {
                try {
                    assertThat(dialog.getOwner()).isEqualTo(owner);
                    assertThat(dialog.getStyle()).isEqualTo(style);
                } finally {
                    dialog.hide();
                }
            });
        });
        shown.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static FxMessages messages() {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n.javafx.messages");
        return new FxMessages(source, Locale.ENGLISH);
    }
}
