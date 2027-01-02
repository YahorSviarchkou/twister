package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.UsersView;
import com.twister.desktop.customer.CustomersView;
import com.twister.desktop.customer.VehicleDialog;
import com.twister.desktop.intake.IntakeView;
import com.twister.desktop.order.OrdersPreset;
import com.twister.desktop.order.OrdersView;
import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.print.PrintPreviewDialog;
import com.twister.desktop.reference.PriceListView;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.desktop.stock.SparesView;
import com.twister.desktop.summary.SummaryView;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.access.SignIn;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.SignInChoicesHandler;
import com.twister.workflow.access.SignInHandler;
import com.twister.workflow.access.SignInResult;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.AddWorkItemHandler;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.CloseWithoutRepairHandler;
import com.twister.workflow.order.DueFilter;
import com.twister.workflow.order.PersonAction;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.RecordDiagnosisHandler;
import com.twister.workflow.order.ShowBoard;
import com.twister.workflow.order.ShowBoardHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.StartDiagnosisHandler;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.SubmitEstimateHandler;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareHandler;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.css.CssParser;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.Clipboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

/**
 * The customers, the summary and the orders with a preset, laid out in English and Russian with the longest texts: no
 * text is cut and each screen adapts to the window.
 */
abstract class CustomersLayoutTest {

    private static final long TIMEOUT_SECONDS = 30;
    private static final String NAME = "Montgomery-Wellington Alexandra Constantinovna";
    private static final String PHONE = "+375290000000";
    private static final String PIN = "1357";
    private static final double DIVIDER_POSITION = 0.24;
    private static final double WIDE = 1100;
    // The card area of a 640 px window beside the expanded side panel, plus the screen's padding of 24 on each side.
    private static final double NARROW = 360 + 2 * 24;
    // What a window of 1100 x 600 leaves a screen beside the expanded side panel, under the top bar.
    private static final double SCREEN_WIDTH = 1100 - 232;
    private static final double SCREEN_HEIGHT = 600 - 52;
    // Accepted on a two-digit day, for an estimate with a thousands separator: the widest dates and amounts.
    private static final LocalDateTime ACCEPTED = LocalDateTime.of(2026, 12, 13, 12, 0);
    private static final Money ESTIMATE = new Money(1_000_000);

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
        var scene = showCustomers();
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
            var orderTexts = visibleTexts(orders).toList();
            var accepted = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                    .withLocale(messages.locale())
                    .format(ACCEPTED);
            assertThat(orderTexts)
                    .extracting(Labeled::getText)
                    .contains(accepted, MoneyFormat.format(ESTIMATE, messages.locale()));
            orderTexts.forEach(CustomersLayoutTest::assertWholeText);
            dragDivider(split, DIVIDER_POSITION);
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
            stage.setWidth(NARROW);
            return null;
        });

        await(() -> scene.getWidth() == NARROW && split.getItems().size() == 1);
        onFx(() -> {
            var card = (ScrollPane) root.lookup("#card");
            assertThat(split.getItems()).containsExactly(card);
            assertThat(card.getWidth()).isCloseTo(split.getWidth(), within(0.5));
            var back = (Button) card.lookup("#back");
            assertThat(back.isVisible() && back.isManaged()).isTrue();
            assertThat(back.getText()).isEqualTo(messages.get("customers.back"));
            assertThat(((FontIcon) back.getGraphic()).getIconCode()).isEqualTo(Feather.ARROW_LEFT);
            assertWholeText(back);
            var header = (Parent) card.lookup(".tw-card-header");
            var viewport = card.localToScene(card.getLayoutBounds());
            assertThat(visibleTexts(header).toList())
                    .extracting(Labeled::getText)
                    .contains(messages.get("customers.back"), NAME, messages.get("customers.edit"));
            visibleTexts(header).forEach(text -> {
                assertWholeText(text);
                var bounds = text.localToScene(text.getLayoutBounds());
                assertThat(bounds.getMinX())
                        .as("left edge of %s", text.getText())
                        .isGreaterThanOrEqualTo(Math.max(0, viewport.getMinX()));
                assertThat(bounds.getMaxX())
                        .as("right edge of %s", text.getText())
                        .isLessThanOrEqualTo(Math.min(scene.getWidth(), viewport.getMaxX()));
            });
            assertWholeText((Button) card.lookup("#editVehicle"));
            assertWholeText((Button) card.lookup("#addVehicle"));
            assertThat(card.lookup("#close").isVisible()).isFalse();
            stage.setWidth(WIDE);
            return null;
        });

        await(() -> scene.getWidth() == WIDE && split.getItems().size() == 2);
        onFx(() -> {
            root.layout();
            assertThat(split.getItems().getFirst()).isSameAs(list);
            assertThat(split.getDividerPositions()[0]).isCloseTo(DIVIDER_POSITION, within(0.002));
            stage.setWidth(NARROW);
            return null;
        });

        await(() -> scene.getWidth() == NARROW && split.getItems().size() == 1);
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

    @Test
    void theDividerComesBackAfterTheWindowShrinksAndGrowsStepByStep() throws Exception {
        var scene = showCustomers();
        Parent root = scene.getRoot();
        var split = onFx(() -> (SplitPane) root.lookup("#split"));
        var table = onFx(() -> (TableView<?>) root.lookup("#customersTable"));
        await(() -> !table.getItems().isEmpty() && table.lookup(".table-row-cell:filled") != null);
        onFx(() -> {
            openFirstCustomer(table);
            return null;
        });
        await(() -> split.getItems().size() == 2 && root.lookup("#ordersTable .tw-status-chip") != null);
        var card = onFx(() -> (Region) root.lookup("#card"));
        double chosen = onFx(() -> {
            dragDivider(split, 0.55);
            root.layout();
            return split.getDividerPositions()[0];
        });
        assertThat(chosen).isCloseTo(0.55, within(0.002));

        // On the way the card is pushed to its minimum, and below 712 it shows alone.
        double narrowestCard = Double.MAX_VALUE;
        for (double width : new double[] {1000, 900, 800, 700, 640, 700, 800, 900, 1000, WIDE}) {
            onFx(() -> {
                stage.setWidth(width);
                return null;
            });
            await(() -> scene.getWidth() == width);
            double cardWidth = onFx(() -> {
                root.layout();
                assertThat(split.getItems()).hasSize(width <= 700 ? 1 : 2);
                return split.getItems().size() == 2 ? card.getWidth() : Double.MAX_VALUE;
            });
            narrowestCard = Math.min(narrowestCard, cardWidth);
        }

        assertThat(onFx(() -> split.getDividerPositions()[0])).isCloseTo(chosen, within(0.002));
        assertThat(narrowestCard).isCloseTo(420, within(1.0));
    }

    // Beside the expanded side panel of the smallest window, and narrow: tiles and lists wrap, texts stay whole, and
    // what does not fit in the height scrolls.
    @Test
    void theSummaryFitsAndScrollsOnASmallWindow() throws Exception {
        var scene = show(SummaryView.class, view -> {}, SCREEN_WIDTH, SCREEN_HEIGHT);
        Parent root = scene.getRoot();
        var messages = context.getBean(FxMessages.class);
        await(() -> root.lookup(".tw-summary-row .tw-status-chip") != null
                && root.lookup(".tw-summary-row").isVisible());

        for (double width : new double[] {SCREEN_WIDTH, NARROW}) {
            onFx(() -> {
                stage.setWidth(width);
                return null;
            });
            await(() -> scene.getWidth() == width);
            onFx(() -> {
                root.layout();
                var texts = visibleTexts(root).toList();
                assertThat(texts)
                        .extracting(Labeled::getText)
                        .contains(
                                messages.get("orders.due.OVERDUE"),
                                messages.get("orders.due.TODAY"),
                                messages.get("order.status.APPROVAL"),
                                messages.get("order.status.WAITING_FOR_PARTS"),
                                messages.get("orders.due.TODAY_OR_OVERDUE"),
                                messages.get("summary.list.waiting.empty"),
                                NAME);
                texts.forEach(CustomersLayoutTest::assertWholeText);
                var scroll = (ScrollPane) root.lookup(".scroll-pane");
                assertThat(root.lookupAll(".tw-tile"))
                        .hasSize(8)
                        .allSatisfy(tile -> assertThat(tile.localToScene(tile.getLayoutBounds())
                                        .getMaxX())
                                .isLessThanOrEqualTo(scroll.localToScene(scroll.getLayoutBounds())
                                        .getMaxX()));
                return null;
            });
        }
        onFx(() -> {
            var scroll = (ScrollPane) root.lookup(".scroll-pane");
            assertThat(scroll.getContent().getLayoutBounds().getHeight())
                    .as("tiles in two columns over both lists")
                    .isGreaterThan(scroll.getViewportBounds().getHeight());
            return null;
        });
    }

    // The longest name a preset has, in a toolbar that is too narrow for one line.
    @Test
    void theToolbarOfTheOrdersKeepsItsChipsWholeWithAPreset() throws Exception {
        var preset = OrdersPreset.of(DueFilter.TODAY_OR_OVERDUE);
        var scene = show(OrdersView.class, orders -> orders.show(preset), SCREEN_WIDTH, SCREEN_HEIGHT);
        Parent root = scene.getRoot();
        await(() -> root.lookup(".table-row-cell:filled") != null);

        onFx(() -> {
            root.layout();
            var chip = (Button) root.lookup("#presetChip");
            assertThat(chip.isVisible()).isTrue();
            assertThat(chip.getText())
                    .isEqualTo(context.getBean(FxMessages.class).get("orders.due.TODAY_OR_OVERDUE"));
            var filters = (Region) root.lookup(".tw-toolbar-filters");
            visibleTexts(filters).forEach(CustomersLayoutTest::assertWholeText);
            assertWholeText((Labeled) root.lookup("#count"));
            var table = root.lookup("#table");
            assertThat(filters.localToScene(filters.getLayoutBounds()).getMaxY())
                    .isLessThan(table.localToScene(table.getLayoutBounds()).getMinY());
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(classes = {SparesView.class, PriceListView.class})
    void theCatalogueShowsItsActionsWholeOnASmallWindow(Class<?> screen) throws Exception {
        signInAndSeedOnce();
        var root = onFx(() -> {
            var themes = context.getBean(ThemeManager.class);
            themes.apply();
            Parent loaded = context.getBean(ViewLoader.class).load(screen).root();
            stage = new Stage();
            stage.setScene(new Scene(loaded, SCREEN_WIDTH, SCREEN_HEIGHT));
            themes.style(stage.getScene());
            stage.show();
            return loaded;
        });
        await(() -> root.lookup("#retire").isVisible()
                && ((TableView<?>) root.lookup("#table")).getItems().size() == 1);

        onFx(() -> {
            var table = (TableView<?>) root.lookup("#table");
            table.getSelectionModel().select(0);
            root.applyCss();
            root.layout();
            visibleTexts(root).forEach(CustomersLayoutTest::assertWholeText);
            return null;
        });
    }

    // Beside the open side panel at 1100 px: every column in full, the phone under the name.
    @Test
    void theOrdersTableFitsWithoutScrollingSideways() throws Exception {
        onFx(() -> {
            signInAndSeedOnce();
            return null;
        });
        // Overdue shows one more line; the other tests share the order, so it gets its date back.
        var orders = new JdbcTemplate(context.getBean(DataSource.class));
        String due = orders.queryForObject("SELECT due_date FROM repair_orders", String.class);
        orders.update("UPDATE repair_orders SET due_date = '2026-12-10'");
        try {
            var scene = show(OrdersView.class, view -> {}, SCREEN_WIDTH, SCREEN_HEIGHT);
            Parent root = scene.getRoot();
            await(() -> !((TableView<?>) root.lookup("#table")).getItems().isEmpty()
                    && root.lookup("#table .tw-status-chip") != null);
            onFx(() -> {
                root.applyCss();
                root.layout();
                var table = (TableView<?>) root.lookup("#table");
                assertThat(table.getVisibleLeafColumns()).hasSize(6);
                // With room for the bar that scrolls many orders.
                assertThat(table.getVisibleLeafColumns().stream()
                                .mapToDouble(TableColumn::getMinWidth)
                                .sum())
                        .isLessThanOrEqualTo(table.getWidth() - 16);
                assertThat(table.getVisibleLeafColumns().stream()
                                .mapToDouble(TableColumn::getWidth)
                                .sum())
                        .isLessThanOrEqualTo(table.getWidth());
                assertThat(visibleTexts(table).toList())
                        .extracting(Labeled::getText)
                        .contains(PHONE, context.getBean(FxMessages.class).get("orders.due.OVERDUE"));
                assertUnder(table, PHONE, NAME);
                assertUnder(
                        table,
                        context.getBean(FxMessages.class).get("orders.due.OVERDUE"),
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                                .withLocale(context.getBean(FxMessages.class).locale())
                                .format(LocalDate.of(2026, 12, 10)));
                visibleTexts(table)
                        .filter(label -> !NAME.equals(label.getText()))
                        .forEach(CustomersLayoutTest::assertWholeText);
                return null;
            });
            onFx(() -> {
                stage.setWidth(1200);
                return null;
            });
            await(() -> ((TableView<?>) root.lookup("#table"))
                            .getVisibleLeafColumns()
                            .size()
                    == 7);
        } finally {
            orders.update("UPDATE repair_orders SET due_date = ?", due);
        }
    }

    // The pages are styled in the window of the preview: opened again and again, no colour is looked up in vain.
    @Test
    void thePrintPreviewFitsTheReceiptToTheWindowWithoutStyleErrors() throws Exception {
        onFx(() -> {
            signInAndSeedOnce();
            CssParser.errorsProperty().clear();
            return null;
        });
        String id = new JdbcTemplate(context.getBean(DataSource.class))
                .queryForObject("SELECT id FROM repair_orders", String.class);
        var order = new OrderId(UUID.fromString(id));
        for (int opened = 0; opened < 10; opened++) {
            var scene = show(PrintPreviewDialog.class, preview -> preview.prepare(order, true), 1040, 760);
            Parent root = scene.getRoot();
            await(() -> root.lookup("#pages .tw-print-number") != null);
            onFx(() -> {
                root.applyCss();
                root.layout();
                root.layout();
                var preview = (ScrollPane) root.lookup("#preview");
                var sheet = (Region) root.lookup(".tw-print-paper");
                double desk = preview.getViewportBounds().getWidth();
                assertThat(sheet.getWidth()).isBetween(desk * 0.85, desk);
                var printer = (ComboBox<?>) root.lookup("#printer");
                // The picker shortens the name of a printer this PC happens to have.
                visibleTexts(root)
                        .filter(label -> !label.getText().equals(printer.getValue()))
                        .forEach(CustomersLayoutTest::assertWholeText);

                ((RadioButton) root.lookup("#roll")).fire();
                ((ToggleButton) root.lookup("#wholePage")).fire();
                root.applyCss();
                root.layout();
                root.layout();
                assertThat(root.lookupAll(".tw-print-paper"))
                        .hasSize(2)
                        .allSatisfy(slip -> assertThat(slip.getBoundsInParent().getHeight())
                                .isLessThanOrEqualTo(preview.getViewportBounds().getHeight()));
                stage.close();
                return null;
            });
        }
        assertThat(onFx(() -> List.copyOf(CssParser.errorsProperty()))).isEmpty();
    }

    @Test
    void theNewVehicleFieldsTakeTwoColumnsWithWholePrompts() throws Exception {
        var scene = show(IntakeView.class, view -> {}, SCREEN_WIDTH, 900);
        Parent root = scene.getRoot();
        onFx(() -> {
            ((TextField) root.lookup("#query")).setText(PHONE.substring(4));
            return null;
        });
        await(() -> root.lookup("#matches").isVisible());
        onFx(() -> {
            root.applyCss();
            root.layout();
            var matches = (ListView<?>) root.lookup("#matches");
            assertThat(matches.getHeight()).isLessThan(60);
            assertThat(root.lookup("#matchesHint").isVisible()).isTrue();
            matches.getSelectionModel().selectFirst();
            matches.getOnMouseClicked().handle(null);
            return null;
        });
        await(() -> root.lookup("#customerCard").isVisible());
        onFx(() -> {
            var add = (Button) ((Parent) root.lookup("#vehicles"))
                    .getChildrenUnmodifiable()
                    .getLast();
            add.fire();
            root.applyCss();
            root.layout();
            var type = root.lookup("#vehicleType").localToScene(0, 0);
            var name = root.lookup("#vehicleName").localToScene(0, 0);
            var brand = (Region) root.lookup("#vehicleBrand");
            assertThat(name.getX()).isGreaterThan(type.getX() + 300);
            assertThat(brand.localToScene(0, 0).getX()).isCloseTo(type.getX(), within(1.0));
            assertThat(brand.localToScene(0, 0).getY()).isGreaterThan(type.getY());
            for (String field : List.of("#vehicleName", "#vehicleBrand")) {
                var input = root.lookup(field) instanceof ComboBox<?> box
                        ? box.getEditor()
                        : (TextField) root.lookup(field);
                var prompt = new Text(input.getPromptText());
                prompt.setFont(input.getFont());
                assertThat(prompt.getLayoutBounds().getWidth())
                        .as(input.getPromptText())
                        .isLessThanOrEqualTo(input.getWidth()
                                - input.getPadding().getLeft()
                                - input.getPadding().getRight());
            }
            return null;
        });
    }

    @Test
    void theVehicleFormOpensWithWhatIsStored() throws Exception {
        onFx(() -> {
            signInAndSeedOnce();
            context.getBean(AddVehicleBrandHandler.class).handle(new AddVehicleBrand("Kugoo"));
            return null;
        });
        var scooter = new OwnedVehicle(
                VehicleId.newId(), "Grey Kugoo", "E_SCOOTER", "Kugoo", "G2", 2024, "grey", "SN 1", "No bell", 3);
        var scene = show(VehicleDialog.class, dialog -> dialog.edit(scooter, List.of(scooter)), 480, 560);
        Parent root = scene.getRoot();

        await(() -> !((ComboBox<?>) root.lookup("#type")).getItems().isEmpty());
        onFx(() -> {
            root.applyCss();
            root.layout();
            var brand = (ComboBox<?>) root.lookup("#brand");
            assertThat(((ComboBox<?>) root.lookup("#type")).getValue()).isNotNull();
            assertThat(brand.getEditor().getText()).isEqualTo("Kugoo");
            assertThat(((TextField) root.lookup("#year")).getText()).isEqualTo("2024");
            assertThat(((TextField) root.lookup("#description")).getText()).isEqualTo("No bell");
            assertThat(root.lookup("#nameRepeated").isVisible()).isFalse();
            assertThat(root.lookup("#type").lookupAll(".list-cell"))
                    .extracting(Labeled.class::cast)
                    .filteredOn(
                            cell -> cell.getText() != null && !cell.getText().isEmpty())
                    .isNotEmpty()
                    .allSatisfy(CustomersLayoutTest::assertWholeText);
            var submit = (Button) root.lookup("#submit");
            assertThat(submit.isDisabled()).isFalse();
            assertWholeText(submit);
            return null;
        });
    }

    @Test
    void theCardOffersNoCancellationBeforeTheOrderIsRead() throws Exception {
        onFx(() -> {
            signInAndSeedOnce();
            var root =
                    context.getBean(ViewLoader.class).load(OrderCardView.class).root();
            assertThat(root.lookup("#cancelOrder").isVisible()).isFalse();
            return null;
        });
    }

    @Test
    void theIntakeAsksForTheConditionAndWhatWasLeft() throws Exception {
        var scene = show(IntakeView.class, view -> {}, SCREEN_WIDTH, SCREEN_HEIGHT);
        Parent root = scene.getRoot();

        onFx(() -> {
            root.applyCss();
            root.layout();
            for (String field : List.of("#conditionLabel", "#itemsLeftLabel")) {
                assertWholeText((Labeled) root.lookup(field));
            }
            return null;
        });
    }

    // An order in approval offers two steps beside its number, with the longest names.
    @Test
    void theCardOfAnOrderInApprovalKeepsItsButtonsAndAmountsWhole() throws Exception {
        var scene = show(
                OrderCardView.class,
                card -> card.show(context.getBean(ShowBoardHandler.class)
                        .handle(new ShowBoard(Set.of(OrderStatus.APPROVAL), null, 1, 0))
                        .rows()
                        .getFirst()
                        .id()),
                SCREEN_WIDTH,
                SCREEN_HEIGHT);
        Parent root = scene.getRoot();
        await(() -> !((Pane) root.lookup("#actionsBox")).getChildren().isEmpty());

        onFx(() -> {
            root.applyCss();
            root.layout();
            assertThat(root.lookup("#cancelOrder").isVisible()).isTrue();
            assertThat(root.lookup("#returnToDiagnosis").isVisible()).isTrue();
            visibleTexts(root.lookup("#returnToDiagnosis").getParent()).forEach(CustomersLayoutTest::assertWholeText);
            var messages = context.getBean(FxMessages.class);
            var buttons = (Pane) root.lookup("#actionsBox");
            assertThat(buttons.getChildren())
                    .extracting(button -> ((Labeled) button).getText())
                    .containsExactly(
                            messages.get("order.action.DECLINE_ESTIMATE"),
                            messages.get("order.action.APPROVE_ESTIMATE"));
            visibleTexts((Parent) buttons.getParent()).forEach(CustomersLayoutTest::assertWholeText);
            visibleTexts((Parent) root.lookup("#summary")).forEach(CustomersLayoutTest::assertWholeText);
            assertThat(((Labeled) root.lookup("#nextText")).getText())
                    .isEqualTo(messages.get("orderCard.next.APPROVAL"));
            visibleTexts((Parent) root.lookup("#nextBox")).forEach(CustomersLayoutTest::assertWholeText);
            assertThat(buttons.localToScene(buttons.getLayoutBounds()).getMaxX())
                    .isLessThanOrEqualTo(scene.getWidth());
            assertThat(((Labeled) root.lookup("#condition")).getText()).isEqualTo("Scratched frame, bell missing");
            assertThat(((Labeled) root.lookup("#itemsLeft")).getText()).isEqualTo("Charger, key");
            return null;
        });
    }

    // The receipt of the work is offered beside the intake documents once the work is done, and not before.
    @Test
    void theCardOfAReadyOrderPrintsTheWorkReceipt() throws Exception {
        OrderId id = onFx(() -> {
            signInAndSeedOnce();
            return acceptAnotherOrder();
        });
        try {
            var scene = show(OrderCardView.class, card -> card.show(id), SCREEN_WIDTH, SCREEN_HEIGHT);
            Parent root = scene.getRoot();
            await(() -> !root.lookup("#print").isDisabled());
            assertThat(onFx(() -> root.lookup("#printWork").isVisible())).isFalse();

            onFx(() -> {
                context.getBean(StartDiagnosisHandler.class).handle(new StartDiagnosis(id));
                context.getBean(RecordDiagnosisHandler.class)
                        .handle(new RecordDiagnosis(id, 0, "Nothing to repair", new Money(500)));
                context.getBean(CloseWithoutRepairHandler.class).handle(new CloseWithoutRepair(id));
                return null;
            });
            await(() -> root.lookup("#printWork").isVisible());
            onFx(() -> {
                root.applyCss();
                root.layout();
                visibleTexts(root.lookup("#printWork").getParent()).forEach(CustomersLayoutTest::assertWholeText);
                return null;
            });

            var preview = show(PrintPreviewDialog.class, dialog -> dialog.prepareWorkReceipt(id), 1040, 760);
            await(() -> preview.getRoot().lookup("#pages .tw-print-totals") != null);
        } finally {
            onFx(() -> {
                forgetOrder(id);
                return null;
            });
        }
    }

    // A mechanic has no action yet at all, so nothing but the missing findings can bring the button.
    @Test
    void aMechanicSeesTheEstimateButtonBeforeAnythingIsFound() throws Exception {
        OrderId id = onFx(() -> {
            signInAndSeedOnce();
            OrderId accepted = acceptAnotherOrder();
            context.getBean(StartDiagnosisHandler.class).handle(new StartDiagnosis(accepted));
            return accepted;
        });
        try {
            var card = show(
                    OrderCardView.class,
                    view -> {
                        var session = context.getBean(DesktopSession.class);
                        session.signIn(new Actor(session.current().userId(), "Max", Set.of(Role.MECHANIC)));
                        view.show(id);
                    },
                    SCREEN_WIDTH,
                    SCREEN_HEIGHT);
            var actions = (Pane) card.getRoot().lookup("#actionsBox");
            await(() -> !actions.getChildren().isEmpty());
            onFx(() -> {
                var submit = (Button) actions.getChildren().getFirst();
                assertThat(submit.getText())
                        .isEqualTo(context.getBean(FxMessages.class).get("order.action.SUBMIT_ESTIMATE"));
                assertThat(submit.isDisabled()).isTrue();
                return null;
            });
        } finally {
            forgetOrder(id);
        }
    }

    // A vehicle that waits: since when and whether the customer knows, in the table and on the card.
    @Test
    void aReadyOrderShowsSinceWhenItWaitsAndTheCardTellsTheCustomer() throws Exception {
        OrderId id = onFx(() -> {
            signInAndSeedOnce();
            OrderId ready = acceptAnotherOrder();
            context.getBean(StartDiagnosisHandler.class).handle(new StartDiagnosis(ready));
            context.getBean(RecordDiagnosisHandler.class)
                    .handle(new RecordDiagnosis(ready, 0, "Worn pads", Money.ZERO));
            context.getBean(CloseWithoutRepairHandler.class).handle(new CloseWithoutRepair(ready));
            return ready;
        });
        try {
            var messages = context.getBean(FxMessages.class);
            String today = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                    .withLocale(messages.locale())
                    .format(LocalDate.now(context.getBean(Clock.class)));
            var card = show(OrderCardView.class, view -> view.show(id), SCREEN_WIDTH, SCREEN_HEIGHT);
            await(() -> card.getRoot().lookup("#tellCustomer") != null);
            onFx(() -> {
                card.getRoot().applyCss();
                card.getRoot().layout();
                assertThat(card.getRoot().lookup("#returnToDiagnosis").isVisible())
                        .isTrue();
                visibleTexts((Parent) card.getRoot().lookup("#actionsBox").getParent())
                        .forEach(CustomersLayoutTest::assertWholeText);
                visibleTexts((Parent) card.getRoot().lookup("#summary")).forEach(CustomersLayoutTest::assertWholeText);
                assertThat(((Labeled) card.getRoot().lookup("#told")).getText())
                        .isEqualTo(messages.get("orderCard.told.none"));
                ((MenuButton) card.getRoot().lookup("#tellCustomer"))
                        .getItems()
                        .getFirst()
                        .fire();
                return null;
            });
            await(() -> ((Labeled) card.getRoot().lookup("#told"))
                    .getText()
                    .contains(messages.get("order.contactChannel.MESSENGER")));
            onFx(() -> {
                assertThat(Clipboard.getSystemClipboard().getString()).contains("City bike");
                stage.close();
                return null;
            });

            var table = show(OrdersView.class, view -> {}, SCREEN_WIDTH, SCREEN_HEIGHT);
            String told = messages.get("orders.told", today);
            await(() -> visibleTexts(table.getRoot()).anyMatch(text -> told.equals(text.getText())));
            onFx(() -> {
                table.getRoot().applyCss();
                table.getRoot().layout();
                assertThat(visibleTexts(table.getRoot()).map(Labeled::getText))
                        .contains(messages.get("orders.ready.since", today));
                visibleTexts((Parent) table.getRoot().lookup("#table"))
                        .filter(label -> !NAME.equals(label.getText()))
                        .forEach(CustomersLayoutTest::assertWholeText);
                return null;
            });
        } finally {
            forgetOrder(id);
        }
    }

    // Beside the list at the width of a small window; an entry leads to its order.
    @Test
    void theStaffScreenShowsWhatAPersonDid() throws Exception {
        var scene = show(UsersView.class, view -> {}, SCREEN_WIDTH, SCREEN_HEIGHT);
        Parent root = scene.getRoot();
        await(() -> !((TableView<?>) root.lookup("#table")).getItems().isEmpty());
        onFx(() -> {
            assertThat(root.lookup("#details").isVisible()).isFalse();
            ((TableView<?>) root.lookup("#table")).getSelectionModel().selectFirst();
            return null;
        });
        await(() -> root.lookup("#activity .list-cell .tw-muted") != null);

        onFx(() -> {
            root.applyCss();
            root.layout();
            var messages = context.getBean(FxMessages.class);
            var details = (Region) root.lookup("#details");
            assertThat(details.localToScene(details.getLayoutBounds()).getMaxX())
                    .isLessThanOrEqualTo(scene.getWidth());
            visibleTexts(details).forEach(CustomersLayoutTest::assertWholeText);
            assertThat(visibleTexts(details).map(Labeled::getText))
                    .contains(messages.get("users.pin.set"), messages.get("users.activity.diagnosis"), "Worn pads");
            return null;
        });

        // What is stored while the screen is shown, as after a quick way back from an order, appears by itself.
        OrderId another = onFx(this::acceptAnotherOrder);
        try {
            await(() -> ((ListView<?>) root.lookup("#activity"))
                    .getItems().stream()
                            .map(PersonAction.class::cast)
                            .anyMatch(action -> action.orderId().equals(another)));
        } finally {
            forgetOrder(another);
        }
    }

    /** Accepts one more order of the seeded customer; {@link #forgetOrder} it in the end. */
    private OrderId acceptAnotherOrder() {
        var first = context.getBean(ShowBoardHandler.class)
                .handle(new ShowBoard(Set.of(), null, 1, 0))
                .rows()
                .getFirst();
        return context.getBean(AcceptOrderHandler.class)
                .handle(new AcceptOrder(
                        first.customerId(),
                        first.subjectId(),
                        "Noise",
                        IntakeNotes.NONE,
                        LocalDate.now(context.getBean(Clock.class))))
                .id();
    }

    /** The other tests share the installation and expect its one order. */
    private void forgetOrder(OrderId id) {
        var jdbc = new JdbcTemplate(context.getBean(DataSource.class));
        String order = id.value().toString();
        jdbc.update("DELETE FROM order_activities WHERE order_id = ?", order);
        jdbc.update("DELETE FROM order_status_changes WHERE order_id = ?", order);
        jdbc.update("DELETE FROM repair_orders WHERE id = ?", order);
    }

    private Scene showCustomers() throws Exception {
        return show(CustomersView.class, view -> {}, WIDE, 900);
    }

    private <C> Scene show(Class<C> screen, Consumer<C> prepare, double width, double height) throws Exception {
        return onFx(() -> {
            signInAndSeedOnce();
            var themes = context.getBean(ThemeManager.class);
            themes.apply();
            var loaded = context.getBean(ViewLoader.class).load(screen);
            prepare.accept(loaded.controller());
            var shown = new Scene(loaded.root(), width, height);
            themes.style(shown);
            stage = new Stage(StageStyle.UNDECORATED);
            stage.setScene(shown);
            stage.show();
            return shown;
        });
    }

    // The tests of a class share the installation, and each ends signed out.
    private void signInAndSeedOnce() {
        var people = context.getBean(SignInChoicesHandler.class)
                .handle(new SignInChoices())
                .people();
        if (people.isEmpty()) {
            seedCustomerAndOrder();
            return;
        }
        var signedIn = (SignInResult.SignedIn) context.getBean(SignInHandler.class)
                .handle(new SignIn(people.getFirst().userId(), new Pin(PIN)));
        context.getBean(DesktopSession.class).signIn(signedIn.actor());
    }

    private void seedCustomerAndOrder() {
        var owner =
                context.getBean(SetUpFirstOwnerHandler.class).handle(new SetUpFirstOwner("Anna Petrova", new Pin(PIN)));
        context.getBean(DesktopSession.class).signIn(owner.actor());
        var customer = context.getBean(RegisterCustomerHandler.class)
                .handle(new RegisterCustomer(
                        "Montgomery-Wellington", "Alexandra", "Constantinovna", PHONE, "customer@example.com"));
        var bike = context.getBean(RegisterVehicleHandler.class)
                .handle(new RegisterVehicle(customer, "City bike", null, null, null, null, null, null, null));
        var order = context.getBean(AcceptOrderHandler.class)
                .handle(new AcceptOrder(
                        customer,
                        bike.asSubject(),
                        "Brakes squeal",
                        new IntakeNotes("Scratched frame, bell missing", "Charger, key"),
                        LocalDate.now(context.getBean(Clock.class))))
                .id();
        context.getBean(StartDiagnosisHandler.class).handle(new StartDiagnosis(order));
        context.getBean(RecordDiagnosisHandler.class).handle(new RecordDiagnosis(order, 0, "Worn pads", Money.ZERO));
        var service = context.getBean(AddServiceTypeHandler.class)
                .handle(new AddServiceType("Brake service", null, ESTIMATE));
        context.getBean(AddSpareHandler.class).handle(new AddSpare("Brake pads", null, null, null, ESTIMATE, 4));
        context.getBean(AddWorkItemHandler.class).handle(new AddWorkItem(order, service, ESTIMATE, List.of()));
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

    // Drags the divider the way a person does, so that the screen takes the position as the person's choice.
    private static void dragDivider(SplitPane split, double position) {
        Parent root = split.getScene().getRoot();
        root.applyCss();
        root.layout();
        var divider = (Region) split.lookup(".split-pane-divider");
        var bounds = divider.localToScene(divider.getLayoutBounds());
        double from = bounds.getCenterX();
        double y = bounds.getCenterY();
        double paneWidth = split.getWidth() - split.snappedLeftInset() - split.snappedRightInset();
        double to = split.localToScene(split.snappedLeftInset(), 0).getX() + position * paneWidth;
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED)) {
            double x = type == MouseEvent.MOUSE_PRESSED ? from : to;
            Event.fireEvent(
                    divider,
                    new MouseEvent(
                            type,
                            x,
                            y,
                            x,
                            y,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            false,
                            false,
                            true,
                            null));
        }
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

    private static void assertUnder(Node table, String lower, String upper) {
        assertThat(textBounds(table, lower).getMinY())
                .as("%s under %s", lower, upper)
                .isGreaterThanOrEqualTo(textBounds(table, upper).getMaxY() - 1);
    }

    private static Bounds textBounds(Node table, String text) {
        return table.lookupAll(".text").stream()
                .filter(node -> node instanceof Text shown
                        && (shown.getText().equals(text)
                                || shown.getText().endsWith("...")
                                        && text.startsWith(shown.getText().replace("...", ""))))
                .findFirst()
                .map(node -> node.localToScene(node.getBoundsInLocal()))
                .orElseThrow(() -> new AssertionError("no text " + text));
    }

    // A label may hold another one as its graphic, so its own text is among those found.
    private static void assertWholeText(Labeled labeled) {
        assertThat(labeled.lookupAll(".text"))
                .as("text skin for %s", labeled.getText())
                .filteredOn(Text.class::isInstance)
                .extracting(rendered -> ((Text) rendered).getText())
                .contains(labeled.getText());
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

    /** Puts the workshop on the day {@link #ACCEPTED}, as orders are accepted at the time of the clock. */
    @TestConfiguration(proxyBeanMethods = false)
    static class OnAcceptedDay {

        @Bean
        Clock clock() {
            Clock system = Clock.systemDefaultZone();
            Instant accepted = ACCEPTED.atZone(system.getZone()).toInstant();
            return Clock.offset(system, Duration.between(system.instant(), accepted));
        }
    }

    @SpringBootTest(
            classes = {TwisterDesktopApplication.class, OnAcceptedDay.class},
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
            classes = {TwisterDesktopApplication.class, OnAcceptedDay.class},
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
