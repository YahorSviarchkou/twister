package com.twister.desktop.customer;

import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.MoneyLabel;
import com.twister.desktop.shared.ui.PageNumbers;
import com.twister.desktop.shared.ui.SectionHeader;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.desktop.vehicle.VehicleTypeNames;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.vehicle.ServiceRecord;
import java.text.Collator;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.animation.PauseTransition;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.ListChangeListener;
import javafx.event.EventTarget;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The customers with their card; see {@link CustomersViewModel}. "New order" goes through the
 * {@link IntakeStarter} bean, if the app has one.
 */
@FxView
public class CustomersView {

    private static final Duration SEARCH_DELAY = Duration.millis(250);
    // Both Primer themes use this padding on each side of the horizontal divider.
    private static final double DIVIDER_PADDING = 2;

    private final CustomersViewModel model;
    private final IntakeStarter intake;
    private final OrdersChangedRelay relay;
    private final Navigator navigator;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;
    private final DateTimeFormatter dates;
    private final NumberFormat counts;
    // One instance, so that the relay can tell it apart when the screen goes away.
    private final Consumer<Set<OrderId>> ordersChanged;
    // The card's minimum width beside the list, from the FXML: the window must leave the list and the card at least
    // that much to show them side by side. Alone, the card takes whatever width there is.
    private double cardBesideList;
    // Where the person left the divider. Width changes only move it as far as the panes' minimums require, so that it
    // comes back when the window grows again.
    private double preferredDivider;
    private boolean draggingDivider;
    private Map<TableColumn<BoardRow, String>, Function<BoardRow, String>> fittedOrderColumns = Map.of();

    @FXML
    private VBox root;

    @FXML
    private TextField search;

    @FXML
    private Button newCustomer;

    @FXML
    private TableView<CustomerMatch> customersTable;

    @FXML
    private TableColumn<CustomerMatch, CustomerMatch> nameColumn;

    @FXML
    private TableColumn<CustomerMatch, String> vehiclesColumn;

    @FXML
    private TableColumn<CustomerMatch, String> ordersColumn;

    @FXML
    private Label customersEmpty;

    @FXML
    private FlowPane pager;

    @FXML
    private HBox pageButtons;

    @FXML
    private Label pageRange;

    @FXML
    private Button previousPage;

    @FXML
    private Button nextPage;

    @FXML
    private SplitPane split;

    @FXML
    private VBox listPane;

    @FXML
    private ScrollPane card;

    @FXML
    private Label fullName;

    @FXML
    private Button edit;

    @FXML
    private Button newOrder;

    @FXML
    private Button close;

    @FXML
    private Button back;

    @FXML
    private Label phone;

    @FXML
    private Label email;

    @FXML
    private Label orderCount;

    @FXML
    private Label total;

    @FXML
    private Label lastVisit;

    @FXML
    private Button addVehicle;

    @FXML
    private Button editVehicle;

    @FXML
    private TableView<OwnedVehicle> vehiclesTable;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleNameColumn;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleTypeColumn;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleBrandColumn;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleModelColumn;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleColourColumn;

    @FXML
    private TableColumn<OwnedVehicle, String> vehicleSerialNumberColumn;

    @FXML
    private TableView<BoardRow> ordersTable;

    @FXML
    private TableColumn<BoardRow, String> orderNumberColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> orderStatusColumn;

    @FXML
    private TableColumn<BoardRow, String> orderAcceptedColumn;

    @FXML
    private TableColumn<BoardRow, String> orderVehicleColumn;

    @FXML
    private TableColumn<BoardRow, String> orderTotalColumn;

    @FXML
    private SectionHeader bookHeader;

    @FXML
    private ListView<ServiceRecord> bookList;

    public CustomersView(
            CustomersViewModel model,
            ObjectProvider<IntakeStarter> intake,
            OrdersChangedRelay relay,
            Navigator navigator,
            Dialogs dialogs,
            Notifier notifier,
            FxMessages messages,
            Clock clock) {
        this.model = model;
        this.intake = intake.getIfAvailable();
        this.relay = relay;
        this.navigator = navigator;
        this.dialogs = dialogs;
        this.notifier = notifier;
        this.messages = messages;
        this.ordersChanged = model::ordersChanged;
        // Visits are shown as the workshop's calendar day, the zone use cases count due dates in.
        this.dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(clock.getZone());
        this.counts = NumberFormat.getIntegerInstance(messages.locale());
    }

    @FXML
    void initialize() {
        model.setIntakeStarter(intake);
        model.setOpener(id -> navigator.open(OrderCardView.class, orderCard -> orderCard.show(id)));
        searchAsYouType();
        customerColumns();
        vehicleColumns();
        orderColumns();
        customersTable.setItems(model.customers());
        model.emptyKeyProperty()
                .addListener((observable, before, key) -> customersEmpty.setText(key == null ? "" : messages.get(key)));
        model.pagerProperty().addListener((observable, before, now) -> showPager(now));
        showPager(null);
        vehiclesTable.setItems(model.vehicles());
        ordersTable.setItems(model.orders());
        bookList.setItems(model.serviceBook());
        bookList.setCellFactory(list -> new ServiceRecordCell());
        // AtlantaFX stripes: one band per order of the book.
        bookList.getStyleClass().add("striped");
        follow(customersTable, model.selectedProperty());
        customersTable.setRowFactory(view -> customerRow());
        close.managedProperty().bind(close.visibleProperty());
        back.managedProperty().bind(back.visibleProperty());
        cardBesideList = card.getMinWidth();
        preferredDivider = split.getDividerPositions()[0];
        // Otherwise the skin shares each width change equally between the panes and the divider wanders off.
        SplitPane.setResizableWithParent(listPane, false);
        SplitPane.setResizableWithParent(card, false);
        rememberDividerDrags();
        model.cardOpenProperty().addListener((observable, before, open) -> showCard(open));
        split.widthProperty()
                .addListener((observable, before, width) ->
                        showCard(model.cardOpenProperty().get()));
        showCard(model.cardOpenProperty().get());
        follow(vehiclesTable, model.selectedVehicleProperty());
        model.selectedProperty().addListener((observable, before, now) -> fill(now));
        model.selectedVehicleProperty().addListener((observable, before, now) -> titleBook(now));
        model.ordersTotalProperty()
                .addListener((observable, before, now) ->
                        total.setText(now == null ? "" : MoneyFormat.format(now, messages.locale())));
        visibleWhen(newCustomer, model.mayManageProperty());
        visibleWhen(edit, model.mayManageProperty());
        visibleWhen(addVehicle, model.mayManageProperty());
        visibleWhen(editVehicle, model.mayManageProperty());
        editVehicle.disableProperty().bind(model.selectedVehicleProperty().isNull());
        visibleWhen(newOrder, model.mayStartOrderProperty());
        ordersTable.setRowFactory(view -> orderRow());
        ordersTable.setOnKeyPressed(key -> {
            if (key.getCode() == KeyCode.ENTER) {
                BoardRow row = ordersTable.getSelectionModel().getSelectedItem();
                model.openOrder(row == null ? null : row.id());
                key.consume();
            }
        });
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.error(key);
            }
        });
        model.doneKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.success(key);
            }
        });
        fill(null);
        titleBook(null);
        root.sceneProperty().addListener((observable, before, scene) -> onScreen(scene != null));
    }

    @FXML
    void newCustomer() {
        dialogs.showModal(
                CustomerDialog.class,
                "customerDialog.title.new",
                dialog -> {},
                closed -> closed.saved().ifPresent(model::customerSaved));
    }

    @FXML
    void edit() {
        CustomerMatch customer = model.selectedProperty().get();
        if (customer == null) {
            return;
        }
        dialogs.showModal(
                CustomerDialog.class,
                "customerDialog.title.edit",
                dialog -> dialog.edit(customer),
                closed -> closed.saved().ifPresentOrElse(model::customerSaved, model::changeGivenUp));
    }

    @FXML
    void addVehicle() {
        CustomerMatch customer = model.selectedProperty().get();
        if (customer == null) {
            return;
        }
        dialogs.showModal(
                VehicleDialog.class,
                "vehicleDialog.title.new",
                dialog -> dialog.forOwner(customer.id(), customer.vehicles()),
                closed -> closed.saved().ifPresent(model::vehicleAdded));
    }

    @FXML
    void editVehicle() {
        CustomerMatch customer = model.selectedProperty().get();
        OwnedVehicle vehicle = model.selectedVehicleProperty().get();
        if (customer == null || vehicle == null) {
            return;
        }
        dialogs.showModal(
                VehicleDialog.class,
                "vehicleDialog.title.edit",
                dialog -> dialog.edit(vehicle, customer.vehicles()),
                closed -> closed.saved().ifPresentOrElse(model::vehicleChanged, model::changeGivenUp));
    }

    @FXML
    void newOrder() {
        model.startOrder();
    }

    @FXML
    void closeCard() {
        model.closeCard();
    }

    @FXML
    void previousPage() {
        model.previousPage();
    }

    @FXML
    void nextPage() {
        model.nextPage();
    }

    private void showPager(CustomersViewModel.Pager page) {
        pager.setVisible(page != null);
        pager.setManaged(page != null);
        if (page == null) {
            return;
        }
        pageRange.setText(messages.get("customers.page", page.from(), page.to(), page.total()));
        previousPage.setDisable(!page.hasPrevious());
        nextPage.setDisable(!page.hasNext());
        pageButtons
                .getChildren()
                .setAll(PageNumbers.around(page.page(), page.pages()).stream()
                        .map(number -> number == PageNumbers.GAP ? new Label("…") : pageButton(number, page.page()))
                        .toList());
        pageButtons.setVisible(page.pages() > 1);
        pageButtons.setManaged(page.pages() > 1);
    }

    private Node pageButton(int number, int current) {
        var button = new ToggleButton(counts.format(number));
        button.setSelected(number == current);
        button.getStyleClass().add("tw-page-number");
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setAccessibleText(messages.get("customers.page.number", number));
        button.setOnAction(event -> {
            // The button of the page shown stays pressed.
            button.setSelected(number == current);
            model.openPage(number);
        });
        return button;
    }

    // Watches orders only while on screen: the navigator keeps the screens behind the order card.
    private void onScreen(boolean shown) {
        if (shown) {
            relay.subscribe(ordersChanged);
            model.shown();
        } else {
            relay.unsubscribe(ordersChanged);
        }
    }

    private void searchAsYouType() {
        var pause = new PauseTransition(SEARCH_DELAY);
        pause.setOnFinished(event -> model.search(search.getText()));
        search.textProperty().addListener((observable, before, now) -> pause.playFromStart());
        search.setOnAction(event -> {
            pause.stop();
            model.search(search.getText());
        });
    }

    private void customerColumns() {
        nameColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        nameColumn.setComparator(
                Comparator.comparing(CustomerMatch::fullName, Collator.getInstance(messages.locale())));
        nameColumn.setCellFactory(column -> new CustomerCell());
        text(vehiclesColumn, customer -> counts.format(customer.vehicles().size()), "tw-num", "tw-count");
        text(ordersColumn, customer -> counts.format(customer.orderCount()), "tw-num", "tw-count");
        vehiclesColumn.visibleProperty().bind(model.cardOpenProperty().not());
        ordersColumn.visibleProperty().bind(model.cardOpenProperty().not());
    }

    private void vehicleColumns() {
        text(vehicleNameColumn, OwnedVehicle::name);
        text(vehicleTypeColumn, vehicle -> orEmpty(VehicleTypeNames.of(vehicle.type(), messages)));
        text(vehicleBrandColumn, vehicle -> orEmpty(vehicle.brand()));
        text(vehicleModelColumn, vehicle -> orEmpty(vehicle.model()));
        text(vehicleColourColumn, vehicle -> orEmpty(vehicle.colour()));
        text(vehicleSerialNumberColumn, vehicle -> orEmpty(vehicle.serialNumber()));
    }

    private void orderColumns() {
        Function<BoardRow, String> number = row -> row.number().toString();
        Function<BoardRow, String> accepted = row -> date(row.acceptedAt());
        Function<BoardRow, String> estimate = row -> MoneyFormat.format(row.estimateTotal(), messages.locale());
        text(orderNumberColumn, number, "tw-num");
        orderStatusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        orderStatusColumn.setCellFactory(column -> new TableCell<>() {
            private final StatusChip chip = new StatusChip(messages);

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                chip.show(empty || row == null ? null : row.status());
                setGraphic(empty || row == null ? null : chip);
            }
        });
        text(orderAcceptedColumn, accepted, "tw-num");
        text(orderVehicleColumn, row -> orEmpty(row.subjectName()));
        text(orderTotalColumn, estimate, "tw-num", "tw-money");
        fittedOrderColumns =
                Map.of(orderNumberColumn, number, orderAcceptedColumn, accepted, orderTotalColumn, estimate);
        ordersTable.sceneProperty().addListener((observable, before, scene) -> fitOrderColumns(true));
        model.orders().addListener((ListChangeListener<BoardRow>) change -> fitOrderColumns(false));
    }

    /**
     * Makes every column but the subject as wide as its header and its widest content in the selected language, so
     * that no date or amount is cut; the subject takes the rest. The status column fits every status, so it is fitted
     * once per scene; the others fit the orders shown.
     */
    private void fitOrderColumns(boolean newScene) {
        Scene scene = ordersTable.getScene();
        if (scene == null) {
            return;
        }
        var probe = new ColumnProbe(ordersTable, scene);
        if (newScene) {
            fix(orderStatusColumn, probe.chipWidth(orderStatusColumn, new StatusChip(messages), OrderStatus.values()));
        }
        fittedOrderColumns.forEach((column, text) -> fix(
                column,
                probe.textWidth(column, model.orders().stream().map(text).toList())));
    }

    // Only a click opens the card: keys move through the list without it.
    // TODO(discuss): a keyboard-only user cannot open the card; should Enter on a customer open it too?
    private TableRow<CustomerMatch> customerRow() {
        var row = new TableRow<CustomerMatch>();
        row.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && !row.isEmpty()) {
                model.openCard();
            }
        });
        return row;
    }

    private void showCard(boolean open) {
        var items = split.getItems();
        double paneWidth = split.getWidth() - split.snappedLeftInset() - split.snappedRightInset();
        double dividerWidth = 2 * split.snapSpaceX(DIVIDER_PADDING);
        boolean besideList = open && paneWidth >= listPane.getMinWidth() + cardBesideList + dividerWidth;
        // Alone, the card may be narrower than beside the list: its header wraps and the back button stays in view.
        card.setMinWidth(besideList ? cardBesideList : 0);
        close.setVisible(besideList);
        back.setVisible(open && !besideList);

        if (besideList) {
            if (items.size() < 2) {
                if (items.getFirst() == listPane) {
                    items.add(card);
                } else {
                    items.addFirst(listPane);
                }
            }
            split.setDividerPositions(dividerFor(paneWidth, dividerWidth));
        } else if (items.size() == 2) {
            items.remove(open ? listPane : card);
        } else {
            Region onlyPane = open ? card : listPane;
            if (items.getFirst() != onlyPane) {
                items.set(0, onlyPane);
            }
        }
    }

    // The person's divider position, moved only as far as the panes' minimums at this width require.
    private double dividerFor(double paneWidth, double dividerWidth) {
        double half = dividerWidth / 2;
        double lowest = (listPane.getMinWidth() + half) / paneWidth;
        double highest = (paneWidth - cardBesideList - half) / paneWidth;
        return Math.clamp(preferredDivider, lowest, highest);
    }

    // Only a drag is the person's choice: layout moves the divider too, to keep the panes at their minimums.
    private void rememberDividerDrags() {
        split.addEventFilter(MouseEvent.MOUSE_PRESSED, press -> draggingDivider = onDivider(press.getTarget()));
        split.addEventFilter(MouseEvent.MOUSE_RELEASED, release -> {
            if (draggingDivider && split.getItems().size() == 2) {
                preferredDivider = split.getDividerPositions()[0];
            }
            draggingDivider = false;
        });
    }

    private boolean onDivider(EventTarget target) {
        for (Node node = target instanceof Node picked ? picked : null;
                node != null && node != split;
                node = node.getParent()) {
            if (node.getStyleClass().contains("split-pane-divider")) {
                return true;
            }
        }
        return false;
    }

    private TableRow<BoardRow> orderRow() {
        var row = new TableRow<BoardRow>();
        row.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2 && !row.isEmpty()) {
                model.openOrder(row.getItem().id());
            }
        });
        return row;
    }

    private void fill(CustomerMatch customer) {
        if (customer == null) {
            return;
        }
        fullName.setText(customer.fullName());
        phone.setText(orEmpty(customer.phone()));
        email.setText(orEmpty(customer.email()));
        orderCount.setText(counts.format(customer.orderCount()));
        lastVisit.setText(
                customer.lastVisit() == null ? messages.get("customers.lastVisit.none") : date(customer.lastVisit()));
    }

    private void titleBook(OwnedVehicle vehicle) {
        bookHeader.setText(
                vehicle == null ? messages.get("customers.book") : messages.get("customers.book.of", vehicle.name()));
    }

    private String date(Instant at) {
        return at == null ? "" : dates.format(at);
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

    // The table follows the model, which keeps the same row picked after the list is read again, and the other way.
    private static <T> void follow(TableView<T> table, ObjectProperty<T> picked) {
        var selection = table.getSelectionModel();
        selection.selectedItemProperty().addListener((observable, before, now) -> picked.set(now));
        picked.addListener((observable, before, now) -> {
            if (now == null) {
                selection.clearSelection();
            } else if (selection.getSelectedItem() != now) {
                selection.select(now);
            }
        });
    }

    private static void visibleWhen(Button button, ObservableBooleanValue condition) {
        button.visibleProperty().bind(condition);
        button.managedProperty().bind(button.visibleProperty());
    }

    private static <T> void text(TableColumn<T, String> column, Function<T, String> value, String... styles) {
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(value.apply(row.getValue())));
        column.getStyleClass().addAll(styles);
    }

    private static void fix(TableColumn<?, ?> column, double width) {
        column.setMinWidth(width);
        column.setPrefWidth(width);
        column.setMaxWidth(width);
    }

    /** A header and a cell styled like those of a table, to measure what its columns show. */
    private static final class ColumnProbe {

        private final TableCell<Object, Object> cell = new TableCell<>();
        private final List<String> cellStyles = List.copyOf(cell.getStyleClass());
        private final Label title = new Label();
        private final StackPane header = new StackPane(title);

        ColumnProbe(TableView<?> like, Scene scene) {
            var row = new VBox(cell);
            row.getStyleClass().add("table-row-cell");
            header.getStyleClass().add("column-header");
            var table = new VBox(header, row);
            table.getStyleClass().setAll(like.getStyleClass());
            new Scene(table).getStylesheets().setAll(scene.getStylesheets());
        }

        // The width the header and every text need in the column's cells without an ellipsis.
        double textWidth(TableColumn<?, ?> column, List<String> texts) {
            styleLike(column);
            var measured = new Text();
            measured.setFont(cell.getFont());
            double widest = 0;
            for (String text : texts) {
                measured.setText(text);
                widest = Math.max(widest, measured.getLayoutBounds().getWidth());
            }
            Insets padding = cell.getLabelPadding();
            double cellWidth = widest
                    + cell.snappedLeftInset()
                    + cell.snappedRightInset()
                    + cell.snapSizeX(padding.getLeft())
                    + cell.snapSizeX(padding.getRight());
            return Math.ceil(Math.max(headerWidth(), cellWidth));
        }

        // The width the header and the chip of every status need.
        double chipWidth(TableColumn<?, ?> column, StatusChip chip, OrderStatus... statuses) {
            styleLike(column);
            cell.setGraphic(chip);
            double widest = 0;
            for (OrderStatus status : statuses) {
                chip.show(status);
                chip.applyCss();
                widest = Math.max(widest, chip.prefWidth(-1));
            }
            cell.setGraphic(null);
            return Math.ceil(Math.max(headerWidth(), widest + cell.snappedLeftInset() + cell.snappedRightInset()));
        }

        private void styleLike(TableColumn<?, ?> column) {
            title.setText(column.getText());
            cell.getStyleClass().setAll(cellStyles);
            // Like a table, which gives its cells the style classes of their column.
            cell.getStyleClass().addAll(column.getStyleClass());
            header.getParent().applyCss();
        }

        private double headerWidth() {
            return title.prefWidth(-1) + header.snappedLeftInset() + header.snappedRightInset();
        }
    }

    private static final class CustomerCell extends TableCell<CustomerMatch, CustomerMatch> {

        private final Label name = new Label();
        private final Label phone = new Label();
        private final VBox content = new VBox(name, phone);

        CustomerCell() {
            name.setWrapText(true);
            phone.setWrapText(true);
            phone.getStyleClass().addAll("tw-num", "tw-muted");
            phone.visibleProperty().bind(phone.textProperty().isNotEmpty());
            phone.managedProperty().bind(phone.visibleProperty());
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        }

        @Override
        protected double computePrefHeight(double width) {
            // TableRow asks for the cell's height without supplying the column width.
            return super.computePrefHeight(
                    width < 0 && getTableColumn() != null ? getTableColumn().getWidth() : width);
        }

        @Override
        protected void updateItem(CustomerMatch customer, boolean empty) {
            super.updateItem(customer, empty);
            if (empty || customer == null) {
                setGraphic(null);
                return;
            }
            name.setText(customer.fullName());
            // TODO(tw-66): phones are shown as stored; format them by the selected locale's conventions.
            phone.setText(orEmpty(customer.phone()));
            setGraphic(content);
        }
    }

    /** One order of the service book: its header, the complaint and findings, then each job with its parts. */
    private final class ServiceRecordCell extends ListCell<ServiceRecord> {

        ServiceRecordCell() {
            // The list's width decides the cell's, never the content's.
            setPrefWidth(0);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        }

        @Override
        protected void updateItem(ServiceRecord record, boolean empty) {
            super.updateItem(record, empty);
            setText(null);
            setGraphic(empty || record == null ? null : content(record));
        }

        private VBox content(ServiceRecord record) {
            var number = new Label(record.number().toString());
            number.getStyleClass().addAll("tw-num", "tw-strong");
            var status = new StatusChip(messages);
            status.show(record.status());
            var visit = new Label(
                    record.handedOverAt() == null
                            ? date(record.acceptedAt())
                            : messages.get(
                                    "customers.book.visit", date(record.acceptedAt()), date(record.handedOverAt())));
            visit.getStyleClass().addAll("tw-num", "tw-muted");
            var sum = new MoneyLabel(messages.locale());
            sum.setMoney(record.total());
            sum.getStyleClass().add("tw-strong");
            var header = new HBox(8, number, status, visit, gap(), sum);
            header.setAlignment(Pos.CENTER_LEFT);

            var content = new VBox(4, header, wrapped(messages.get("customers.book.complaint", record.complaint())));
            content.setPadding(new Insets(4, 0, 8, 0));
            if (record.findings() != null) {
                content.getChildren().add(wrapped(messages.get("customers.book.findings", record.findings())));
            }
            for (ServiceRecord.Job job : record.jobs()) {
                content.getChildren().add(job(job));
                for (OrderCard.Part part : job.parts()) {
                    var line = new Label(messages.get(
                            "customers.book.part",
                            part.spareName() == null ? messages.get("orderCard.unknown") : part.spareName(),
                            counts.format(part.quantity())));
                    line.getStyleClass().add("tw-muted");
                    line.setPadding(new Insets(0, 0, 0, 16));
                    content.getChildren().add(line);
                }
            }
            // As wide as the cell, so that long texts wrap instead of widening the list.
            content.prefWidthProperty().bind(widthProperty().subtract(snappedLeftInset() + snappedRightInset()));
            return content;
        }

        private HBox job(ServiceRecord.Job job) {
            var service = new Label(job.service() == null ? messages.get("orderCard.unknown") : job.service());
            // Declined extra work was never done, like cancelled work; a proposal still waiting stays as it is.
            if (job.status() == WorkItemStatus.CANCELLED || job.status() == WorkItemStatus.DECLINED) {
                service.getStyleClass().add("tw-muted");
            }
            var status = new StatusChip(messages);
            status.show(job.status());
            var sum = new MoneyLabel(messages.locale());
            sum.setMoney(job.total());
            var line = new HBox(8, service, status, gap(), sum);
            line.setAlignment(Pos.CENTER_LEFT);
            return line;
        }

        private static Label wrapped(String text) {
            var label = new Label(text);
            label.setWrapText(true);
            return label;
        }

        private static Region gap() {
            var gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            return gap;
        }
    }
}
