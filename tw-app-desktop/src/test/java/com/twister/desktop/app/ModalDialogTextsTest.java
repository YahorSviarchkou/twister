package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.ChangePinDialog;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.OwnerChangeDialog;
import com.twister.desktop.access.SignInModeDialog;
import com.twister.desktop.access.UserDialog;
import com.twister.desktop.intake.IntakeView;
import com.twister.desktop.order.OrderReasonDialog;
import com.twister.desktop.order.card.DeclineExtraWorkDialog;
import com.twister.desktop.order.card.PaymentDialog;
import com.twister.desktop.order.card.PaymentDialogViewModel;
import com.twister.desktop.order.card.WorkItemDialog;
import com.twister.desktop.order.card.WorkItemDialogViewModel;
import com.twister.desktop.print.PrintPreviewDialog;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.stock.SpareDialog;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.Balance;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.OrderTexts;
import com.twister.domain.order.SubjectId;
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
import com.twister.workflow.access.UserSummary;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.StatusEntry;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareHandler;
import com.twister.workflow.stock.SpareRow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Checks that modal dialog content fits in English and Russian, including content that appears after the window
 * opens. Each language starts on a new installation in its own application context; tests that need it still empty
 * run first.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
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

        var shown = await(() -> dialogWindow("#warning").filter(stage -> {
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

    // Issue 182: on a new installation the work item dialog showed an empty service list and no way forward.
    @Test
    @Order(1)
    void anEmptyPriceListOffersTheOwnerToCreateAService() throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        var messages = context.getBean(FxMessages.class);
        call(() -> {
            applyThemeAndSignInOwner();
            return null;
        });
        Platform.runLater(() -> dialogs.showModal(
                WorkItemDialog.class,
                "workItemDialog.title",
                dialog -> dialog.prepare(OrderId.newId(), WorkItemDialogViewModel.Mode.ESTIMATE)));

        Scene shown = await(() -> dialogWindow("#servicesEmpty")
                .map(Window::getScene)
                .filter(scene -> scene.getRoot().lookup("#servicesEmpty").isVisible()
                        && cutOff(scene).isEmpty()
                        && outside(scene).isEmpty()));
        call(() -> {
            Parent root = shown.getRoot();
            assertThat(root.lookup("#service").isVisible()).isFalse();
            assertThat(root.lookup("#service").isManaged()).isFalse();
            var create = (Button) root.lookup("#createService");
            assertThat(onView(create)).isTrue();
            assertThat(create.getText()).isEqualTo(messages.get("workItemDialog.services.create"));
            assertThat(root.lookup("#servicesOwnerAdds").isVisible()).isFalse();
            assertThat(visibleLabels(root))
                    .extracting(Labeled::getText)
                    .contains(
                            messages.get("workItemDialog.services.empty"),
                            messages.get("workItemDialog.spares.empty"),
                            messages.get("workItemDialog.spares.create"));
            assertThat(root.lookup("#spare").isVisible()).isFalse();
            assertThat(root.lookup("#addPart").isVisible()).isFalse();
            assertThat(cutOff(shown)).as("texts cut off in the empty state").isEmpty();
            assertThat(outside(shown)).as("controls outside in the empty state").isEmpty();
            return null;
        });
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
    void theNewPersonDialogGrowsWhenAnOwnerNeedsTheConfirmingPin() throws Exception {
        showForm(UserDialog.class, "userDialog.title.new", dialog -> {});
        Stage shown = await(() -> dialogWindow("#ownerPin"));
        call(() -> {
            assertThat(shown.getScene().lookup("#ownerPinFields").isVisible()).isFalse();
            shown.getScene().getRoot().lookupAll(".check-box").stream()
                    .map(CheckBox.class::cast)
                    .filter(box -> box.getText()
                            .equals(context.getBean(FxMessages.class).get("access.role.OWNER")))
                    .forEach(CheckBox::fire);
            return null;
        });

        await(() -> Optional.of(shown.getScene())
                .filter(scene -> scene.lookup("#ownerPinFields").isVisible())
                .filter(scene -> cutOff(scene).isEmpty() && outside(scene).isEmpty()));
    }

    @Test
    void theChangesOfAnotherOwnerAskForThePinAndFit() throws Exception {
        var messages = context.getBean(FxMessages.class);
        var owner = new UserSummary(UserId.newId(), "Konstantin Konstantinopolsky", Set.of(Role.OWNER), true, true, 0);

        showForm(OwnerChangeDialog.class, "ownerChange.title", dialog -> dialog.prepare(owner));
        Stage leaves = await(() -> dialogWindow("#intro"));
        call(() -> {
            assertThat(visibleWrapped(leaves.getScene().getRoot()))
                    .extracting(Labeled::getText)
                    .contains(messages.get("ownerChange.leaves", owner.displayName()));
            assertThat(cutOff(leaves.getScene())).isEmpty();
            assertThat(outside(leaves.getScene())).isEmpty();
            return null;
        });
        call(() -> {
            leaves.hide();
            return null;
        });

        showForm(ChangePinDialog.class, "users.resetPin", dialog -> dialog.resetFor(owner));
        Stage reset = await(() -> dialogWindow("#currentLabel"));
        call(() -> {
            assertThat(((Label) reset.getScene().lookup("#currentLabel")).getText())
                    .startsWith(messages.get("pinDialog.ownerPin"));
            assertThat(reset.getScene().lookup("#current").isVisible()).isTrue();
            assertThat(cutOff(reset.getScene())).isEmpty();
            assertThat(outside(reset.getScene())).isEmpty();
            return null;
        });
    }

    private <T> void showForm(Class<T> dialogType, String titleKey, Consumer<T> prepare) throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        call(() -> {
            applyThemeAndSignInOwner();
            return null;
        });
        // Waits in showAndWait until the test closes the window.
        Platform.runLater(() -> dialogs.showModal(dialogType, titleKey, prepare));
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
            ComboBox<ServiceTypeRow> service = comboBox(root, "#service");
            service.getSelectionModel().select(named(service, "Replace cable", ServiceTypeRow::name));
            ComboBox<SpareRow> spare = comboBox(root, "#spare");
            spare.show();
            // Other tests add spares too: the long one may be below the rows on view.
            @SuppressWarnings("unchecked")
            var list = (ListView<SpareRow>) ((ComboBoxListViewSkin<?>) spare.getSkin()).getPopupContent();
            list.scrollTo(named(spare, name, SpareRow::name));
            return list;
        });
        var popupCell = await(() -> popup.lookupAll(".list-cell").stream()
                .filter(Labeled.class::isInstance)
                .map(Labeled.class::cast)
                .filter(cell -> cell.isVisible()
                        && cell.getText() != null
                        && cell.getText().startsWith(name))
                .filter(cell -> cell.lookup(".text") != null)
                .findFirst());
        var spare = call(() -> {
            assertThat(popupCell.isWrapText()).isTrue();
            assertThat(showsWholeText(popupCell)).isTrue();
            ComboBox<SpareRow> picker = comboBox(shown.getRoot(), "#spare");
            picker.getSelectionModel().select(named(picker, name, SpareRow::name));
            picker.hide();
            return picker;
        });
        // The closed picker shows the picked spare whole as well, on as many lines as it needs.
        var picked = await(() -> Optional.ofNullable(spare.lookup(".list-cell"))
                .map(Labeled.class::cast)
                .filter(cell -> cell.getText() != null && cell.getText().startsWith(name))
                .filter(cell -> cell.lookup(".text") != null && showsWholeText(cell)));
        call(() -> {
            assertThat(picked.isWrapText()).isTrue();
            var addPart = (Button) shown.getRoot().lookup("#addPart");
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

    // The reason appears once the amount no longer covers what is due, after the window took its size.
    @Test
    void theHandoverWithADebtIsShownWhole() throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        call(() -> {
            applyThemeAndSignInOwner();
            return null;
        });
        Platform.runLater(() -> dialogs.showModal(
                PaymentDialog.class,
                "paymentDialog.title.HAND_OVER",
                dialog -> dialog.prepare(PaymentDialogViewModel.Mode.HAND_OVER, readyOrder())));
        Stage shown = await(() -> dialogWindow("#receiptNumber"));

        call(() -> {
            Scene scene = shown.getScene();
            assertThat(cutOff(scene)).isEmpty();
            assertThat(outside(scene)).isEmpty();
            assertThat(scene.lookup("#noteBox").isVisible()).isFalse();
            ((TextField) scene.lookup("#amount")).setText("1");
            return null;
        });

        await(() -> Optional.of(shown.getScene())
                .filter(scene -> scene.lookup("#noteBox").isVisible())
                .filter(scene -> cutOff(scene).isEmpty() && outside(scene).isEmpty()));
    }

    private static OrderCard readyOrder() {
        var now = Instant.parse("2026-12-05T10:00:00Z");
        var mechanic = UserId.newId();
        var row = new BoardRow(
                OrderId.newId(),
                new OrderNumber(2026, 1234),
                OrderStatus.READY,
                CustomerId.newId(),
                "Konstantinopolskaya",
                "Aleksandra",
                "Vladimirovna",
                "+375291234567",
                new SubjectId(UUID.randomUUID()),
                "The black city bike with a child seat and two baskets",
                "Brakes squeal",
                new Money(1_250_000),
                true,
                new Balance(new Money(1_255_000), new Money(100_000)),
                now,
                LocalDate.of(2026, 12, 8),
                false,
                0,
                now,
                null,
                5);
        return new OrderCard(
                row,
                IntakeNotes.NONE,
                new OrderCard.Diagnosis("Worn pads", new Money(5_000), mechanic, "Oleg", now),
                null,
                List.of(),
                List.of(new StatusEntry<>(null, OrderStatus.READY, mechanic, "Oleg", now, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                Set.of());
    }

    private void checkFormFits(Class<?> dialogType, String titleKey, Consumer<Scene> checkContent) throws Exception {
        var dialogs = context.getBean(Dialogs.class);
        String title = context.getBean(FxMessages.class).get(titleKey);
        call(() -> {
            applyThemeAndSignInOwner();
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

    // Review of issue 183: the parts pushed the add button and the actions out of a window as high as the screen.
    @Test
    void manyPartsScrollAndKeepThePickerAndTheActionsOnALowWindow() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var themes = context.getBean(ThemeManager.class);
        int count = 20;
        call(() -> {
            applyThemeAndSignInOwner();
            var spares = context.getBean(AddSpareHandler.class);
            for (int i = 1; i <= count; i++) {
                spares.handle(new AddSpare("Valve cap %02d".formatted(i), null, null, null, new Money(1_20), 50));
            }
            return null;
        });
        Region root = call(() -> (Region) views.load(WorkItemDialog.class).root());
        ComboBox<SpareRow> spare = comboBox(root, "#spare");
        List<SpareRow> caps = await(() -> {
            List<SpareRow> found = spare.getItems().stream()
                    .filter(row -> row.name().startsWith("Valve cap "))
                    .toList();
            return found.size() == count ? Optional.of(found) : Optional.empty();
        });

        record Fit(double height, List<Node> outside, List<String> cutOff, List<String> belowWindow, boolean scrolls) {}
        List<Fit> fits = call(() -> {
            var addPart = (Button) root.lookup("#addPart");
            for (SpareRow cap : caps) {
                spare.setValue(cap);
                addPart.fire();
            }
            // Laid out once at its own size first: the width it opens at, and the least height it keeps there.
            var opening = new Scene(root);
            themes.style(opening);
            root.applyCss();
            root.layout();
            double width = root.prefWidth(-1);
            double least = root.minHeight(width);
            opening.setRoot(new Region());
            List<Fit> measured = new ArrayList<>();
            // The minimum the window keeps (see ContentFit) and a work area 720 high.
            for (double height : List.of(least, 690.0)) {
                var scene = new Scene(root, width, height);
                themes.style(scene);
                root.applyCss();
                root.resize(width, height);
                for (int pass = 0; pass < 3; pass++) {
                    root.layout();
                }
                var scroll = (ScrollPane) root.lookup("#partsScroll");
                var parts = (Region) root.lookup("#parts");
                List<String> belowWindow = Stream.of("#spare", "#addPart", "#total", "#saveButton", "#cancelButton")
                        .filter(id -> scene(root.lookup(id)).getMaxY() > height + 0.5)
                        .toList();
                measured.add(new Fit(
                        height,
                        outside(scene),
                        cutOff(scene),
                        belowWindow,
                        scroll.getViewportBounds().getHeight() < parts.getHeight()));
                scene.setRoot(new Region());
            }
            return measured;
        });

        for (Fit fit : fits) {
            assertThat(fit.outside()).as("controls outside at %s", fit.height()).isEmpty();
            assertThat(fit.belowWindow())
                    .as("below the window at %s", fit.height())
                    .isEmpty();
            assertThat(fit.cutOff()).as("texts cut off at %s", fit.height()).isEmpty();
            assertThat(fit.scrolls()).as("parts scroll at %s", fit.height()).isTrue();
        }
    }

    // Issue 86: the window could be made so low that the reason or the note shrank to one line.
    @Test
    void theReasonAndTheNoteKeepThreeRowsInTheLowestWindow() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var themes = context.getBean(ThemeManager.class);
        Map<Class<?>, String> areas = Map.of(OrderReasonDialog.class, "#reason", DeclineExtraWorkDialog.class, "#note");

        Map<String, Double> hidden = call(() -> {
            themes.apply();
            Map<String, Double> measured = new TreeMap<>();
            areas.forEach((dialog, selector) -> {
                var root = (Region) views.load(dialog).root();
                var area = (TextArea) root.lookup(selector);
                area.setText("Customer changed their mind\nWill come back in spring\nTook the bike home");
                // Laid out once at its own size first: the width it opens at, and the least height it keeps there.
                var scene = new Scene(root);
                themes.style(scene);
                root.applyCss();
                root.layout();
                double width = root.prefWidth(-1);
                double least = root.minHeight(width);
                // The minimum the window keeps, see ContentFit.
                root.resize(width, least);
                for (int pass = 0; pass < 3; pass++) {
                    root.layout();
                }
                measured.put(dialog.getSimpleName(), TextAreas.hiddenText(area));
                scene.setRoot(new Region());
            });
            return measured;
        });

        assertThat(hidden)
                .allSatisfy((dialog, text) ->
                        assertThat(text).as("text hidden in %s", dialog).isLessThanOrEqualTo(0.5));
    }

    @Test
    void aReasonThatIsTooLongIsRefusedInTheWindowAndStays() throws Exception {
        var views = context.getBean(ViewLoader.class);
        call(() -> {
            var loaded = views.load(OrderReasonDialog.class);
            var stage = new Stage();
            stage.setScene(new Scene(loaded.root()));
            stage.show();
            var reason = (TextArea) loaded.root().lookup("#reason");
            var error = (Label) loaded.root().lookup("#error");
            assertThat(error.isVisible()).isFalse();

            reason.setText("x".repeat(OrderTexts.REASON_MAX + 1));
            ((Button) loaded.root().lookup("#ok")).fire();

            assertThat(stage.isShowing()).isTrue();
            assertThat(error.isVisible()).isTrue();
            assertThat(error.getText())
                    .isEqualTo(context.getBean(FxMessages.class).get("order.reason.tooLong"));
            assertThat(loaded.controller().reason()).isEmpty();

            reason.setText("x".repeat(OrderTexts.REASON_MAX));
            assertThat(error.isVisible()).isFalse();
            ((Button) loaded.root().lookup("#ok")).fire();

            assertThat(stage.isShowing()).isFalse();
            assertThat(loaded.controller().reason()).isPresent();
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

    // With every warning and a failure on, the printer, the paper and the buttons stay in sight on a low window; only
    // the preview gives way.
    @Test
    void thePrintBarStaysWholeOnALowWindow() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var themes = context.getBean(ThemeManager.class);
        var messages = context.getBean(FxMessages.class);

        call(() -> {
            themes.apply();
            var root = (Region) views.load(PrintPreviewDialog.class).root();
            var scene = new Scene(root, 1040, 760);
            themes.style(scene);
            root.applyCss();
            for (String warning :
                    List.of("#noPrinters", "#rollMissing", "#settingsMissing", "#workshopMissing", "#error")) {
                Node node = root.lookup(warning);
                node.visibleProperty().unbind();
                node.setVisible(true);
            }
            var error = (Label) root.lookup("#error");
            error.textProperty().unbind();
            error.setText(messages.get("print.failed") + " " + messages.get("print.failed"));
            root.applyCss();
            root.layout();
            double narrowest = Math.ceil(root.minWidth(-1));
            for (double width : List.of(narrowest, 1040.0)) {
                // The minimum the window keeps (see ContentFit), a work area 720 high, and the size it opens at.
                for (double height : List.of(root.minHeight(width), 690.0, 760.0)) {
                    String size = width + " x " + height;
                    root.resize(width, height);
                    root.layout();
                    root.layout();
                    Bounds preview = scene(root.lookup("#preview"));
                    Bounds bar = scene(root.lookup(".tw-print-bar"));
                    Bounds print = scene(root.lookup("#print"));
                    assertThat(preview.getHeight()).as("preview at %s", size).isGreaterThanOrEqualTo(100);
                    assertThat(preview.getMaxY()).as("preview at %s", size).isLessThanOrEqualTo(bar.getMinY() + 0.5);
                    assertThat(bar.getMaxY()).as("bar at %s", size).isLessThanOrEqualTo(height + 0.5);
                    assertThat(print.getMaxX()).as("print at %s", size).isLessThanOrEqualTo(width);
                    assertThat(error.isVisible() && bar.contains(scene(error)))
                            .as("failure in the bar at %s", size)
                            .isTrue();
                    assertThat(cutOff(scene)).as("texts cut off at %s", size).isEmpty();
                }
                assertThat(root.minHeight(width)).as("lowest at %s", width).isLessThanOrEqualTo(600);
            }
            scene.setRoot(new Region());
            return null;
        });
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

    // The labeled's own text node, a child of its skin: a lookup would also reach the text of its graphic, such as the
    // marker of a required field.
    private static boolean showsWholeText(Labeled labeled) {
        return labeled.getChildrenUnmodifiable().stream()
                .anyMatch(
                        child -> child instanceof Text text && labeled.getText().equals(text.getText()));
    }

    /**
     * The controls on view that do not fit into the window on any side: the confirmation and the buttons. Controls in
     * a scroll pane are reached by scrolling it.
     */
    private static List<Node> outside(Scene scene) {
        return Stream.concat(
                        scene.getRoot().lookupAll(".check-box").stream(), scene.getRoot().lookupAll(".button").stream())
                .filter(ModalDialogTextsTest::onView)
                .filter(control -> !inScrollPane(control))
                .filter(button -> {
                    Bounds bounds = scene(button);
                    return bounds.getMinX() < 0
                            || bounds.getMaxX() > scene.getWidth()
                            || bounds.getMinY() < 0
                            || bounds.getMaxY() > scene.getHeight();
                })
                .toList();
    }

    private static boolean inScrollPane(Node node) {
        for (Parent at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof ScrollPane) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static <T> ComboBox<T> comboBox(Parent root, String selector) {
        return (ComboBox<T>) root.lookup(selector);
    }

    private static <T> T named(ComboBox<T> picker, String name, Function<T, String> nameOf) {
        return picker.getItems().stream()
                .filter(row -> name.equals(nameOf.apply(row)))
                .findFirst()
                .orElseThrow();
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
