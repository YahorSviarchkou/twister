package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.SignInModeDialog;
import com.twister.desktop.access.UserDialog;
import com.twister.desktop.intake.IntakeView;
import com.twister.desktop.print.PrintPreviewDialog;
import com.twister.desktop.stock.SpareDialog;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.CreateUserHandler;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Checks that modal dialog content fits in English and Russian, each in its own application context.
 */
abstract class ModalDialogTextsTest {

    private static final long TIMEOUT_SECONDS = 30;

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        FxPlatform.start();
    }

    @AfterEach
    void closeWindowsAndLock() throws Exception {
        call(() -> {
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            context.getBean(DesktopSession.class).lock();
            return null;
        });
    }

    @Test
    void theWarningAboutTurningPinOffIsShownWhole() throws Exception {
        var session = context.getBean(DesktopSession.class);
        var dialogs = context.getBean(Dialogs.class);
        call(() -> {
            context.getBean(ThemeManager.class).apply();
            var owner = context.getBean(SetUpFirstOwnerHandler.class)
                    .handle(new SetUpFirstOwner("Anna Petrova", new Pin("1357")));
            session.signIn(owner.actor());
            // A second person makes the dialog warn.
            context.getBean(CreateUserHandler.class)
                    .handle(new CreateUser("Ivan Sokolov", Set.of(Role.MECHANIC), new Pin("2468")));
            return null;
        });

        // Waits in showAndWait until the test closes the window.
        Platform.runLater(() -> dialogs.showModal(
                SignInModeDialog.class, "signInMode.off.title", dialog -> dialog.prepare(SignInMode.NAME_PICK)));

        var shown = await(() -> dialogWindow().filter(stage -> {
            Scene scene = stage.getScene();
            return scene.getRoot().lookup("#warning").isVisible()
                    && cutOff(scene).isEmpty()
                    && outside(scene).isEmpty();
        }));
        assertThat(call(shown::getOwner)).isNull();
        assertThat(call(shown::getStyle)).isEqualTo(StageStyle.DECORATED);
        assertThat(call(() -> visibleWrapped(shown.getScene().getRoot()).size()))
                .isGreaterThanOrEqualTo(3);
    }

    @Test
    void theNewPersonDialogFitsWithAllRoleHints() throws Exception {
        checkFormFits(UserDialog.class, "userDialog.title.new", scene -> {
            var messages = context.getBean(FxMessages.class);
            assertThat(visibleWrapped(scene.getRoot()))
                    .extracting(Labeled::getText)
                    .contains(
                            messages.get("userDialog.role.OWNER.hint"),
                            messages.get("userDialog.role.FRONT_DESK.hint"),
                            messages.get("userDialog.role.MECHANIC.hint"));
        });
    }

    @Test
    void theNewSpareDialogFitsWithTheMissingFieldsSummary() throws Exception {
        checkFormFits(SpareDialog.class, "spareDialog.title.new", scene -> {
            var messages = context.getBean(FxMessages.class);
            Parent root = scene.getRoot();
            var needed = (Label) root.lookup("#stillNeeded");
            var submit = (Button) root.lookup("#submit");
            assertThat(needed.isVisible()).isTrue();
            assertThat(submit.isDisabled()).isTrue();
            assertThat(needed.getText())
                    .isEqualTo(messages.get(
                            "form.stillNeeded",
                            messages.get("spareDialog.name") + ", " + messages.get("spareDialog.price")));

            ((TextField) root.lookup("#name")).setText("Brake cable");
            ((TextField) root.lookup("#price")).setText("0");

            assertThat(submit.isDisabled()).isFalse();
            assertThat(needed.isManaged()).isFalse();
        });
    }

    // The intake is a screen, not a dialog, but its footer has to fit the same way: 860 wide is the content area of the
    // smallest window the shell tests use, next to the expanded side panel.
    @Test
    void theIntakeFooterListsEverythingStillNeededWhole() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var themes = context.getBean(ThemeManager.class);
        var messages = context.getBean(FxMessages.class);
        call(() -> {
            themes.apply();
            context.getBean(DesktopSession.class)
                    .signIn(new Actor(UserId.newId(), "Anna Petrova", Set.of(Role.FRONT_DESK)));
            var root = (Region) views.load(IntakeView.class).root();
            var scene = new Scene(root, 860, 760);
            themes.style(scene);
            root.applyCss();
            root.layout();
            root.layout();
            var needed = (Label) root.lookup("#acceptNeeded");
            var accept = (Button) root.lookup("#accept");

            assertThat(needed.getText())
                    .isEqualTo(messages.get(
                            "form.stillNeeded",
                            String.join(
                                    ", ",
                                    messages.get("intake.required.customer"),
                                    messages.get("intake.required.vehicle"),
                                    messages.get("intake.required.complaint"),
                                    messages.get("intake.required.due"))));
            assertThat(accept.isDisabled()).isTrue();
            assertThat(cutOff(scene)).isEmpty();
            assertThat(scene(needed).getMaxX())
                    .isLessThanOrEqualTo(scene(accept).getMinX());
            assertThat(scene(accept).getMaxX()).isLessThanOrEqualTo(scene.getWidth());
            scene.setRoot(new Region());
            return null;
        });
    }

    private void checkFormFits(Class<?> dialogType, String titleKey, Consumer<Scene> checkContent) throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        String title = context.getBean(FxMessages.class).get(titleKey);
        call(() -> {
            context.getBean(ThemeManager.class).apply();
            context.getBean(DesktopSession.class).signIn(new Actor(UserId.newId(), "Anna Petrova", Set.of(Role.OWNER)));
            return null;
        });
        Platform.runLater(() -> dialogs.showModal(dialogType, titleKey, dialog -> {}));
        Stage shown = await(() -> Window.getWindows().stream()
                .filter(window -> window instanceof Stage && window.isShowing())
                .map(Stage.class::cast)
                .filter(stage -> title.equals(stage.getTitle()))
                .findFirst());
        call(() -> {
            Scene scene = shown.getScene();
            assertThat(cutOff(scene)).isEmpty();
            assertThat(outside(scene)).isEmpty();
            checkContent.accept(scene);
            return null;
        });
    }

    // Review of issue 150: with every warning on, the options ran under the print button on a low window, and a print
    // failure under the options could be scrolled out of sight while the print button stayed there.
    @Test
    void thePrintOptionsStayAboveTheActionsOnALowWindow() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var themes = context.getBean(ThemeManager.class);
        var messages = context.getBean(FxMessages.class);

        record Fit(
                double height,
                double optionsBottom,
                double actionsTop,
                double actionsBottom,
                boolean errorInActions,
                List<String> cutOff) {}
        List<Fit> fits = call(() -> {
            themes.apply();
            var root = (Region) views.load(PrintPreviewDialog.class).root();
            var scene = new Scene(root, 1040, 760);
            themes.style(scene);
            // The options are in a scroll pane: its skin puts them into the tree.
            root.applyCss();
            for (String warning : List.of("#noPrinters", "#rollMissing", "#workshopMissing")) {
                Node node = root.lookup(warning);
                node.visibleProperty().unbind();
                node.setVisible(true);
            }
            var error = (Label) root.lookup("#error");
            error.textProperty().unbind();
            error.setText(messages.get("print.failed") + " " + messages.get("print.failed"));
            root.applyCss();
            root.layout();
            List<Fit> measured = new ArrayList<>();
            // The minimum the window keeps (see ContentFit), a work area 720 high, and the size it opens at.
            for (double height : List.of(root.minHeight(1040), 690.0, 760.0)) {
                root.resize(1040, height);
                root.layout();
                root.layout();
                Bounds options = scene(root.lookup(".tw-print-options-pane"));
                Bounds actions = scene(root.lookup(".tw-print-actions"));
                Bounds failure = scene(error);
                measured.add(new Fit(
                        height,
                        options.getMaxY(),
                        actions.getMinY(),
                        actions.getMaxY(),
                        error.isVisible() && actions.contains(failure),
                        cutOff(scene)));
            }
            scene.setRoot(new Region());
            return measured;
        });

        for (Fit fit : fits) {
            assertThat(fit.optionsBottom()).as("options at %s", fit.height()).isLessThanOrEqualTo(fit.actionsTop());
            assertThat(fit.actionsBottom()).as("actions at %s", fit.height()).isLessThanOrEqualTo(fit.height() + 0.5);
            assertThat(fit.errorInActions())
                    .as("failure beside the actions at %s", fit.height())
                    .isTrue();
            assertThat(fit.cutOff()).as("texts cut off at %s", fit.height()).isEmpty();
        }
    }

    private static Bounds scene(Node node) {
        return node.localToScene(node.getBoundsInLocal());
    }

    private static Optional<Stage> dialogWindow() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage && window.isShowing())
                .map(Stage.class::cast)
                .filter(stage -> stage.getScene().getRoot().lookup("#warning") != null)
                .findFirst();
    }

    /** The wrapped texts on view that the skin shortened with "…". */
    private static List<String> cutOff(Scene scene) {
        return visibleWrapped(scene.getRoot()).stream()
                .filter(labeled -> !(labeled.lookup(".text") instanceof Text text)
                        || !text.getText().equals(labeled.getText()))
                .map(Labeled::getText)
                .toList();
    }

    /** The controls on view that do not fit into the window: the confirmation and the buttons below the texts. */
    private static List<Node> outside(Scene scene) {
        return Stream.concat(
                        scene.getRoot().lookupAll(".check-box").stream(), scene.getRoot().lookupAll(".button").stream())
                .filter(ModalDialogTextsTest::onView)
                .filter(button -> {
                    Bounds bounds = scene(button);
                    return bounds.getMinX() < 0
                            || bounds.getMaxX() > scene.getWidth()
                            || bounds.getMinY() < 0
                            || bounds.getMaxY() > scene.getHeight();
                })
                .toList();
    }

    private static List<Labeled> visibleWrapped(Parent root) {
        List<Labeled> found = new ArrayList<>();
        collectWrapped(root, found);
        return found;
    }

    private static void collectWrapped(Node node, List<Labeled> found) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Labeled labeled
                && labeled.isWrapText()
                && !labeled.getText().isEmpty()) {
            found.add(labeled);
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectWrapped(child, found));
        }
    }

    private static boolean onView(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static <T> T await(Callable<Optional<T>> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (true) {
            Optional<T> found = call(condition);
            if (found.isPresent()) {
                return found.get();
            }
            assertThat(System.nanoTime()).as("time left to wait").isLessThan(deadline);
            Thread.sleep(20);
        }
    }

    private static <T> T call(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static void emptyFolder(String dataDir) throws IOException {
        Path folder = Path.of(dataDir);
        if (Files.exists(folder)) {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    @SpringBootTest(
            classes = TwisterDesktopApplication.class,
            properties = {"twister.data-dir=${user.dir}/" + English.DATA_DIR, "twister.javafx.locale=en_US"})
    @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
    static class English extends ModalDialogTextsTest {

        static final String DATA_DIR = "build/test-data/modal-dialog-texts-en";

        @BeforeAll
        static void newInstallation() throws IOException {
            emptyFolder(DATA_DIR);
        }
    }

    @SpringBootTest(
            classes = TwisterDesktopApplication.class,
            properties = {"twister.data-dir=${user.dir}/" + Russian.DATA_DIR, "twister.javafx.locale=ru_RU"})
    @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
    static class Russian extends ModalDialogTextsTest {

        static final String DATA_DIR = "build/test-data/modal-dialog-texts-ru";

        @BeforeAll
        static void newInstallation() throws IOException {
            emptyFolder(DATA_DIR);
        }
    }
}
