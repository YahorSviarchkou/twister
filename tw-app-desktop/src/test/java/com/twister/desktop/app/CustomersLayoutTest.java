package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.customer.CustomersView;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.domain.access.Pin;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.AddWorkItemHandler;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.RecordDiagnosisHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.StartDiagnosisHandler;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.SubmitEstimateHandler;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

abstract class CustomersLayoutTest {

    private static final long TIMEOUT_SECONDS = 30;
    private static final String NAME = "Montgomery-Wellington Alexandra Constantinovna";
    private static final String PHONE = "+375290000000";
    private static final double DIVIDER_POSITION = 0.24;

    private final ApplicationContext context;
    private Stage stage;

    CustomersLayoutTest(ApplicationContext context) {
        this.context = context;
    }

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        FxPlatform.start();
    }

    @AfterEach
    void closeWindow() throws Exception {
        onFx(() -> {
            if (stage != null) {
                stage.hide();
                stage.getScene().setRoot(new Region());
            }
            context.getBean(DesktopSession.class).lock();
            return null;
        });
    }

    @Test
    void customerTextsFitAndTheCardAdaptsToTheWindow() throws Exception {
        var scene = onFx(() -> {
            seedCustomerAndOrder();
            var themes = context.getBean(ThemeManager.class);
            themes.apply();
            var loaded = context.getBean(ViewLoader.class).load(CustomersView.class);
            var shown = new Scene(loaded.root(), 1100, 900);
            themes.style(shown);
            stage = new Stage(StageStyle.UNDECORATED);
            stage.setScene(shown);
            stage.show();
            return shown;
        });
        Parent root = scene.getRoot();
        var split = onFx(() -> (SplitPane) root.lookup("#split"));
        var list = onFx(() -> (Region) root.lookup("#listPane"));
        var table = onFx(() -> (TableView<?>) root.lookup("#customersTable"));
        var messages = context.getBean(FxMessages.class);
        await(() -> !table.getItems().isEmpty() && table.lookup(".table-row-cell:filled") != null);

        onFx(() -> {
            assertThat(scene.getWidth()).isCloseTo(1100, within(0.5));
            assertThat(split.getItems()).containsExactly(list);
            assertThat(table.getVisibleLeafColumns()).hasSize(3);
            openFirstCustomer(table);
            return null;
        });
        await(() -> root.lookup("#ordersTable .tw-status-chip") != null
                && root.lookup("#edit").isVisible()
                && root.lookup("#newOrder").isVisible());
        onFx(() -> {
            var card = (ScrollPane) root.lookup("#card");
            var header = (Parent) card.lookup(".tw-card-header");
            assertThat(split.getItems()).containsExactly(list, card);
            assertThat(list.getWidth()).isGreaterThanOrEqualTo(240);
            assertThat(card.getWidth()).isGreaterThanOrEqualTo(420);
            assertThat(table.getVisibleLeafColumns()).hasSize(1);

            var listTexts = table.lookupAll(".table-cell").stream()
                    .map(TableCell.class::cast)
                    .filter(cell -> !cell.isEmpty() && cell.isVisible())
                    .flatMap(CustomersLayoutTest::visibleTexts)
                    .toList();
            assertThat(listTexts).extracting(Labeled::getText).containsExactlyInAnyOrder(NAME, PHONE);
            assertThat(listTexts).allSatisfy(CustomersLayoutTest::assertWholeText);
            assertThat(visibleTexts(header).toList())
                    .extracting(Labeled::getText)
                    .contains(NAME, messages.get("customers.edit"), messages.get("customers.newOrder"));
            visibleTexts(header).forEach(CustomersLayoutTest::assertWholeText);

            var orders = (TableView<?>) card.lookup("#ordersTable");
            var chip = (StatusChip) orders.lookup(".tw-status-chip");
            assertThat(chip.getText()).isEqualTo(messages.get("order.status.APPROVAL"));
            assertWholeText(chip);
            assertThat(chip.getWidth()).isGreaterThanOrEqualTo(chip.prefWidth(-1));
            var subject = orders.getColumns().get(3);
            assertThat(subject.getWidth()).isGreaterThan(subject.getPrefWidth());
            split.setDividerPosition(0, DIVIDER_POSITION);
            root.layout();
            assertThat(split.getDividerPositions()[0]).isCloseTo(DIVIDER_POSITION, within(0.002));
            var name = listTexts.stream()
                    .filter(label -> NAME.equals(label.getText()))
                    .findFirst()
                    .orElseThrow();
            assertWholeText(name);
            var oneLine = new Text(NAME);
            oneLine.setFont(name.getFont());
            assertThat(name.lookup(".text").getLayoutBounds().getHeight())
                    .isGreaterThan(oneLine.getLayoutBounds().getHeight());
            stage.setWidth(640);
            return null;
        });

        await(() -> scene.getWidth() == 640 && split.getItems().size() == 1);
        onFx(() -> {
            var card = (ScrollPane) root.lookup("#card");
            assertThat(split.getItems()).containsExactly(card);
            assertThat(card.getWidth()).isCloseTo(split.getWidth(), within(0.5));
            var back = (Button) card.lookup("#back");
            assertThat(back.isVisible() && back.isManaged()).isTrue();
            assertThat(back.getText()).isEqualTo(messages.get("customers.back"));
            assertThat(((FontIcon) back.getGraphic()).getIconCode()).isEqualTo(Feather.ARROW_LEFT);
            assertWholeText(back);
            assertWholeText((Labeled) card.lookup("#fullName"));
            assertThat(card.lookup("#close").isVisible()).isFalse();
            stage.setWidth(1100);
            return null;
        });

        await(() -> scene.getWidth() == 1100 && split.getItems().size() == 2);
        onFx(() -> {
            root.layout();
            assertThat(split.getItems().getFirst()).isSameAs(list);
            assertThat(split.getDividerPositions()[0]).isCloseTo(DIVIDER_POSITION, within(0.002));
            stage.setWidth(640);
            return null;
        });

        await(() -> scene.getWidth() == 640 && split.getItems().size() == 1);
        onFx(() -> {
            ((Button) root.lookup("#back")).fire();
            root.layout();
            assertThat(split.getItems()).containsExactly(list);
            assertThat(list.getWidth()).isCloseTo(split.getWidth(), within(0.5));
            assertThat(table.getVisibleLeafColumns()).hasSize(3);
            assertThat(table.getSelectionModel().getSelectedItem()).isNull();
            return null;
        });
    }

    private void seedCustomerAndOrder() {
        var owner = context.getBean(SetUpFirstOwnerHandler.class)
                .handle(new SetUpFirstOwner("Anna Petrova", new Pin("1357")));
        context.getBean(DesktopSession.class).signIn(owner.actor());
        var customer = context.getBean(RegisterCustomerHandler.class)
                .handle(new RegisterCustomer(
                        "Montgomery-Wellington", "Alexandra", "Constantinovna", PHONE, "customer@example.com"));
        var bike = context.getBean(RegisterVehicleHandler.class)
                .handle(new RegisterVehicle(customer, "City bike", null, null, null, null, null, null, null, null));
        var order = context.getBean(AcceptOrderHandler.class)
                .handle(new AcceptOrder(
                        customer, bike.asSubject(), "Brakes squeal", LocalDate.now(context.getBean(Clock.class))))
                .id();
        context.getBean(StartDiagnosisHandler.class).handle(new StartDiagnosis(order));
        context.getBean(RecordDiagnosisHandler.class).handle(new RecordDiagnosis(order, "Worn pads", Money.ZERO));
        var labour = new Money(100_000);
        var service =
                context.getBean(AddServiceTypeHandler.class).handle(new AddServiceType("Brake service", null, labour));
        context.getBean(AddWorkItemHandler.class).handle(new AddWorkItem(order, service, labour, List.of()));
        context.getBean(SubmitEstimateHandler.class).handle(new SubmitEstimate(order));
    }

    private static void openFirstCustomer(TableView<?> table) {
        table.getSelectionModel().selectFirst();
        var row = table.lookupAll(".table-row-cell").stream()
                .map(TableRow.class::cast)
                .filter(cell -> cell.getIndex() == 0 && !cell.isEmpty())
                .findFirst()
                .orElseThrow();
        row.fireEvent(new MouseEvent(
                MouseEvent.MOUSE_CLICKED,
                0,
                0,
                0,
                0,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                true,
                null));
    }

    private static Stream<Labeled> visibleTexts(Node node) {
        if (!node.isVisible()) {
            return Stream.empty();
        }
        Stream<Labeled> own = node instanceof Labeled labeled
                        && labeled.getText() != null
                        && !labeled.getText().isEmpty()
                ? Stream.of(labeled)
                : Stream.empty();
        if (node instanceof Parent parent) {
            return Stream.concat(
                    own, parent.getChildrenUnmodifiable().stream().flatMap(CustomersLayoutTest::visibleTexts));
        }
        return own;
    }

    private static void assertWholeText(Labeled labeled) {
        assertThat(labeled.lookup(".text"))
                .as("text skin for %s", labeled.getText())
                .isInstanceOfSatisfying(
                        Text.class, rendered -> assertThat(rendered.getText()).isEqualTo(labeled.getText()));
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (!onFx(condition::getAsBoolean)) {
            assertThat(System.nanoTime()).as("time left to wait for the layout").isLessThan(deadline);
            Thread.sleep(20);
        }
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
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
    static class English extends CustomersLayoutTest {

        static final String DATA_DIR = "build/test-data/customers-layout-en";

        @Autowired
        English(ApplicationContext context) {
            super(context);
        }

        @BeforeAll
        static void newInstallation() throws IOException {
            emptyFolder(DATA_DIR);
        }
    }

    @SpringBootTest(
            classes = TwisterDesktopApplication.class,
            properties = {"twister.data-dir=${user.dir}/" + Russian.DATA_DIR, "twister.javafx.locale=ru_RU"})
    @DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
    static class Russian extends CustomersLayoutTest {

        static final String DATA_DIR = "build/test-data/customers-layout-ru";

        @Autowired
        Russian(ApplicationContext context) {
            super(context);
        }

        @BeforeAll
        static void newInstallation() throws IOException {
            emptyFolder(DATA_DIR);
        }
    }
}
