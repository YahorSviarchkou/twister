package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.SignInModeDialog;
import com.twister.desktop.order.card.WorkItemDialog;
import com.twister.desktop.order.card.WorkItemDialogViewModel;
import com.twister.desktop.print.PrintPreviewDialog;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.CreateUserHandler;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareHandler;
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
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Checks that modal dialog text fits in English and Russian, including content that appears after the window opens.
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
        var dialogs = context.getBean(Dialogs.class);
        call(() -> {
            applyThemeAndSignInOwner();
            // A second person makes the dialog warn.
            context.getBean(CreateUserHandler.class)
                    .handle(new CreateUser("Ivan Sokolov", Set.of(Role.MECHANIC), new Pin("2468")));
            return null;
        });

        // Waits in showAndWait until the test closes the window.
        Platform.runLater(() -> dialogs.showModal(
                SignInModeDialog.class, "signInMode.off.title", dialog -> dialog.prepare(SignInMode.NAME_PICK)));

        var shown = await(() -> dialogWindow("#warning")
                .map(Window::getScene)
                .filter(scene -> scene.getRoot().lookup("#warning").isVisible())
                .filter(scene -> cutOff(scene).isEmpty() && outside(scene).isEmpty()));
        assertThat(call(() -> visibleWrapped(shown.getRoot()).size())).isGreaterThanOrEqualTo(3);
    }

    @Test
    void theWorkItemDialogFitsTheAddButtonAndALongPartName() throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        var messages = context.getBean(FxMessages.class);
        String name = "Stainless steel inner cable for a mechanical rear derailleur";
        call(() -> {
            applyThemeAndSignInOwner();
            context.getBean(AddServiceTypeHandler.class)
                    .handle(new AddServiceType("Replace cable", null, new Money(15_00)));
            context.getBean(AddSpareHandler.class).handle(new AddSpare(name, null, null, null, new Money(3_50), 5));
            return null;
        });
        Platform.runLater(() -> dialogs.showModal(
                WorkItemDialog.class,
                "workItemDialog.title",
                dialog -> dialog.prepare(OrderId.newId(), WorkItemDialogViewModel.Mode.ESTIMATE)));

        Scene shown = await(() -> dialogWindow("#addPart").map(Window::getScene).filter(scene -> {
            var service = (ComboBox<?>) scene.getRoot().lookup("#service");
            var spare = (ComboBox<?>) scene.getRoot().lookup("#spare");
            return !service.getItems().isEmpty() && !spare.getItems().isEmpty();
        }));
        var popup = call(() -> {
            Parent root = shown.getRoot();
            for (String id : List.of("#labourTotal", "#partsTotal", "#total")) {
                assertThat(((Label) root.lookup(id)).getText()).isEqualTo(messages.get("workItemDialog.amount.none"));
            }
            assertThat(((Label) root.lookup("#totalHint")).getText())
                    .isEqualTo(messages.get("workItemDialog.total.hint.service"));
            assertThat(root.lookup("#addPart").isDisabled()).isTrue();
            ((ComboBox<?>) root.lookup("#service")).getSelectionModel().selectFirst();
            var spare = (ComboBox<?>) root.lookup("#spare");
            spare.show();
            return ((ComboBoxListViewSkin<?>) spare.getSkin()).getPopupContent();
        });
        var popupCell = await(() -> popup.lookupAll(".list-cell").stream()
                .filter(Labeled.class::isInstance)
                .map(Labeled.class::cast)
                .filter(cell -> cell.isVisible()
                        && cell.getText() != null
                        && cell.getText().startsWith(name))
                .filter(cell -> cell.lookup(".text") != null)
                .findFirst());
        call(() -> {
            assertThat(popupCell.isWrapText()).isTrue();
            assertThat(showsWholeText(popupCell)).isTrue();
            Parent root = shown.getRoot();
            var spare = (ComboBox<?>) root.lookup("#spare");
            spare.getSelectionModel().selectFirst();
            spare.hide();
            var addPart = (Button) root.lookup("#addPart");
            assertThat(addPart.isDisabled()).isFalse();
            addPart.fire();
            return null;
        });

        var partName = await(() -> visibleWrapped(shown.getRoot()).stream()
                .filter(label -> name.equals(label.getText()) && label.lookup(".text") != null)
                .filter(label -> outside(shown).isEmpty())
                .findFirst());
        call(() -> {
            Parent root = shown.getRoot();
            assertThat(cutOff(shown))
                    .as("texts cut off in the work item dialog")
                    .isEmpty();
            for (Node control : partName.getParent().getChildrenUnmodifiable()) {
                assertThat(scene(control).getMaxX())
                        .as("part line fits in the scene")
                        .isLessThanOrEqualTo(shown.getWidth());
            }
            assertThat(((Label) root.lookup("#total")).getText())
                    .isEqualTo(MoneyFormat.format(new Money(18_50), messages.locale()));
            assertThat(root.lookup("#totalHint").isVisible()).isFalse();
            assertThat(root.lookup("#totalHint").isManaged()).isFalse();
            return null;
        });
    }

    private void applyThemeAndSignInOwner() {
        context.getBean(ThemeManager.class).apply();
        var owner = context.getBean(UserAccounts.class).all().stream()
                .filter(UserAccount::isActiveOwner)
                .map(UserAccount::toActor)
                .findFirst()
                .orElseGet(() -> context.getBean(SetUpFirstOwnerHandler.class)
                        .handle(new SetUpFirstOwner("Anna Petrova", new Pin("1357")))
                        .actor());
        context.getBean(DesktopSession.class).signIn(owner);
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

    private static Optional<Stage> dialogWindow(String selector) {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage && window.isShowing())
                .map(Stage.class::cast)
                .filter(stage -> stage.getScene().getRoot().lookup(selector) != null)
                .findFirst();
    }

    /** The texts on view that the skin shortened with "…". */
    private static List<String> cutOff(Scene scene) {
        return visibleLabels(scene.getRoot()).stream()
                .filter(labeled -> !showsWholeText(labeled))
                .map(Labeled::getText)
                .toList();
    }

    private static boolean showsWholeText(Labeled labeled) {
        return labeled.lookup(".text") instanceof Text text && labeled.getText().equals(text.getText());
    }

    /** The controls on view that do not fit into the window: the confirmation and the buttons below the texts. */
    private static List<Node> outside(Scene scene) {
        return Stream.concat(
                        scene.getRoot().lookupAll(".check-box").stream(), scene.getRoot().lookupAll(".button").stream())
                .filter(ModalDialogTextsTest::onView)
                .filter(button -> button.localToScene(button.getBoundsInLocal()).getMaxY() > scene.getHeight())
                .toList();
    }

    private static List<Labeled> visibleWrapped(Parent root) {
        return visibleLabels(root).stream().filter(Labeled::isWrapText).toList();
    }

    private static List<Labeled> visibleLabels(Parent root) {
        List<Labeled> found = new ArrayList<>();
        collectLabels(root, found);
        return found;
    }

    private static void collectLabels(Node node, List<Labeled> found) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Labeled labeled
                && labeled.getText() != null
                && !labeled.getText().isEmpty()) {
            found.add(labeled);
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectLabels(child, found));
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
