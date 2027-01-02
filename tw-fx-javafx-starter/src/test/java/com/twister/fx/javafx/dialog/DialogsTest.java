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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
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

    private static class Kept implements SuspendableDialog {}

    @Test
    void aSuspendedDialogComesBackAsItWasAndItsOpenerKeepsWaiting() throws Exception {
        showOwner();
        var outer = new TextField("typed");
        var inner = new TextField("typed on top");
        when(views.load(Kept.class))
                .thenReturn(Fx.call(() -> new View<>(new Pane(outer), new Kept())))
                .thenReturn(Fx.call(() -> new View<>(new Pane(inner), new Kept())));
        var opener = open(Kept.class);
        var openerOfInner = open(Kept.class);

        Fx.run(dialogs::suspend);
        Fx.run(() -> assertThat(Window.getWindows()).hasSize(1));
        assertThat(opener.isDone()).isFalse();
        assertThat(openerOfInner.isDone()).isFalse();

        Fx.run(dialogs::resume);
        Fx.run(() -> {
            assertThat(outer.getText()).isEqualTo("typed");
            assertThat(inner.getScene().getWindow().isShowing()).isTrue();
            inner.getScene().getWindow().hide();
        });
        openerOfInner.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(opener.isDone()).isFalse();
        Fx.run(() -> outer.getScene().getWindow().hide());
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Test
    void discardedDialogsEndForTheirOpenersWithoutComingBack() throws Exception {
        showOwner();
        when(views.load(Kept.class))
                .thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())))
                .thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())));
        var opener = open(Kept.class);
        var openerOfInner = open(Kept.class);
        Fx.run(dialogs::suspend);

        Fx.run(dialogs::discardSuspended);

        openerOfInner.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        Fx.run(dialogs::resume);
        Fx.run(() -> assertThat(Window.getWindows()).hasSize(1));
    }

    @Test
    void aDialogThatFinishedWhileSuspendedEndsOnResumeAndItsOpenerGoesOn() throws Exception {
        showOwner();
        var root = Fx.call(Pane::new);
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(root, new Kept())));
        var closed = new ArrayList<Kept>();
        var opener = open(Kept.class, closed);
        Fx.run(dialogs::suspend);

        Fx.run(() -> DialogWindow.close(root));
        Fx.run(() -> assertThat(Window.getWindows()).hasSize(1));
        assertThat(opener.isDone()).as("waits for the person").isFalse();

        Fx.run(dialogs::resume);
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(closed).hasSize(1);
        Fx.run(() -> assertThat(Window.getWindows()).hasSize(1));
    }

    @Test
    void nothingFollowsADialogThatFinishedButWasDiscarded() throws Exception {
        showOwner();
        var root = Fx.call(Pane::new);
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(root, new Kept())));
        var closed = new ArrayList<Kept>();
        var opener = open(Kept.class, closed);
        Fx.run(dialogs::suspend);
        Fx.run(() -> DialogWindow.close(root));

        Fx.run(dialogs::discardSuspended);

        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(closed).isEmpty();
    }

    @Test
    void anAnswerThatComesAfterTheDialogWasDiscardedIsHarmless() throws Exception {
        showOwner();
        var root = Fx.call(Pane::new);
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(root, new Kept())));
        var closed = new ArrayList<Kept>();
        var opener = open(Kept.class, closed);
        Fx.run(dialogs::suspend);
        Fx.run(dialogs::discardSuspended);
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);

        Fx.run(() -> DialogWindow.close(root));

        assertThat(closed).isEmpty();
        Fx.run(() -> assertThat(Window.getWindows()).hasSize(1));
    }

    @Test
    void aDialogThatClosesItselfOnTheScreenIsFollowedAtOnce() throws Exception {
        showOwner();
        var root = Fx.call(Pane::new);
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(root, new Kept())));
        var closed = new ArrayList<Kept>();
        var opener = open(Kept.class, closed);

        Fx.run(() -> DialogWindow.close(root));

        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(closed).hasSize(1);
    }

    @Test
    void aDialogThatIsNotKeptClosesWithWhatLiesOverIt() throws Exception {
        showOwner();
        when(views.load(Object.class)).thenReturn(Fx.call(() -> new View<>(new Pane(), new Object())));
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())));
        var opener = open(Object.class);
        var openerOfInner = open(Kept.class);

        Fx.run(dialogs::suspend);

        openerOfInner.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Test
    void closingTheAppEndsASuspendedDialog() throws Exception {
        var owner = showOwner();
        when(views.load(Kept.class)).thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())));
        var opener = open(Kept.class);
        Fx.run(dialogs::suspend);

        Fx.run(owner::hide);

        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Test
    void closingTheAppEndsSuspendedDialogsThatLieOverEachOther() throws Exception {
        var owner = showOwner();
        when(views.load(Kept.class))
                .thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())))
                .thenReturn(Fx.call(() -> new View<>(new Pane(), new Kept())));
        var opener = open(Kept.class);
        var openerOfInner = open(Kept.class);
        Fx.run(() -> assertThat(((Stage) Window.getWindows().getLast()).getOwner())
                .isNotNull()
                .isNotEqualTo(owner));
        Fx.run(dialogs::suspend);

        Fx.run(owner::hide);

        openerOfInner.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
        opener.get(Fx.TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    /** As {@link #open(Class)}, and collects the dialogs something follows. */
    private <C> FutureTask<Void> open(Class<C> controller, List<C> closed) throws Exception {
        var opener =
                new FutureTask<Void>(() -> dialogs.showModal(controller, INFO_TITLE, opened -> {}, closed::add), null);
        Platform.runLater(opener);
        Fx.run(() -> {});
        return opener;
    }

    /** Opens the dialog over the one opened last and returns once it is on the screen. */
    private FutureTask<Void> open(Class<?> controller) throws Exception {
        var opener = new FutureTask<Void>(() -> dialogs.showModal(controller, INFO_TITLE, opened -> {}), null);
        Platform.runLater(opener);
        Fx.run(() -> {});
        return opener;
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
