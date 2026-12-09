package com.twister.desktop.order.card;

import com.twister.desktop.order.CancelOrderDialog;
import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.print.PrintPreview;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * The card of one order; see {@link OrderCardViewModel}. Other screens open it with {@code navigator.open(
 * OrderCardView.class, card -> card.show(orderId))}; its back button returns to them. While it is on screen it reads
 * the order again whenever {@link OrdersChangedRelay} reports a change of it.
 */
@FxView
public class OrderCardView {

    // The order's own steps open on the estimate; once the work runs, the items matter most.
    private static final EnumSet<OrderStatus> ESTIMATE_FIRST =
            EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, OrderStatus.APPROVAL);

    private final OrderCardViewModel model;
    private final OrdersChangedRelay relay;
    private final Navigator navigator;
    private final PrintPreview printPreview;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;
    private final DateTimeFormatter dates;
    private final DateTimeFormatter times;
    private final NumberFormat counts;

    @FXML
    private VBox root;

    @FXML
    private Label title;

    @FXML
    private HBox statusBox;

    @FXML
    private Button print;

    @FXML
    private HBox actionsBox;

    @FXML
    private Label customer;

    @FXML
    private Label phone;

    @FXML
    private Label vehicle;

    @FXML
    private Label dueDate;

    @FXML
    private Hyperlink changeDueDate;

    @FXML
    private Label overdue;

    @FXML
    private Label estimate;

    @FXML
    private Label approval;

    @FXML
    private TabPane tabs;

    @FXML
    private Tab diagnosisTab;

    @FXML
    private Tab itemsTab;

    @FXML
    private Label complaint;

    @FXML
    private TextArea findings;

    @FXML
    private TextField fee;

    @FXML
    private Button saveDiagnosis;

    @FXML
    private Label diagnosedBy;

    @FXML
    private Button addItem;

    @FXML
    private TableView<OrderCard.Item> estimateTable;

    @FXML
    private Label estimateTotal;

    @FXML
    private TableView<OrderCard.Item> itemsTable;

    @FXML
    private TableView<HistoryLine> historyTable;

    private final StatusChip status;
    // One instance, so that the relay can tell it apart when the card leaves the screen.
    private final Consumer<Set<OrderId>> ordersChanged;
    private boolean shownBefore;
    private boolean tabChosen;

    public OrderCardView(
            OrderCardViewModel model,
            OrdersChangedRelay relay,
            Navigator navigator,
            PrintPreview printPreview,
            Dialogs dialogs,
            Notifier notifier,
            FxMessages messages,
            Clock clock) {
        this.model = model;
        this.relay = relay;
        this.ordersChanged = model::ordersChanged;
        this.navigator = navigator;
        this.printPreview = printPreview;
        this.dialogs = dialogs;
        this.notifier = notifier;
        this.messages = messages;
        this.dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(messages.locale());
        this.times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(clock.getZone());
        this.counts = NumberFormat.getIntegerInstance(messages.locale());
        this.status = new StatusChip(messages);
    }

    @FXML
    void initialize() {
        statusBox.getChildren().add(status);
        // Showing the card already took ORDER_VIEW, which is all a reprint needs.
        print.disableProperty().bind(model.cardProperty().isNull());
        setUpEstimateTable();
        setUpItemsTable();
        setUpHistoryTable();
        historyTable.setItems(model.history());
        findings.textProperty().bindBidirectional(model.findingsProperty());
        fee.textProperty().bindBidirectional(model.feeProperty());
        findings.editableProperty().bind(model.mayDiagnoseProperty());
        fee.editableProperty().bind(model.mayDiagnoseProperty());
        saveDiagnosis.visibleProperty().bind(model.mayDiagnoseProperty());
        saveDiagnosis.managedProperty().bind(saveDiagnosis.visibleProperty());
        addItem.visibleProperty().bind(model.mayDiagnoseProperty());
        addItem.managedProperty().bind(addItem.visibleProperty());
        changeDueDate.visibleProperty().bind(model.mayChangeDueDateProperty());
        changeDueDate.managedProperty().bind(changeDueDate.visibleProperty());
        model.actions().addListener((ListChangeListener<OrderAction>) change -> showActions());
        model.cardProperty().addListener((observable, before, card) -> fill(card));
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
        root.sceneProperty().addListener((observable, before, scene) -> onScreen(scene != null));
    }

    /** Shows this order; call it from the {@code prepare} of {@link Navigator#open}. */
    public void show(OrderId id) {
        model.open(id);
    }

    @FXML
    void back() {
        navigator.back();
    }

    @FXML
    void print() {
        printPreview.open(model.orderId());
    }

    @FXML
    void recordDiagnosis() {
        model.recordDiagnosis();
    }

    @FXML
    void addItem() {
        OrderId id = model.orderId();
        var dialog =
                dialogs.showModal(WorkItemDialog.class, "workItemDialog.title", controller -> controller.prepare(id));
        if (dialog.saved()) {
            model.itemAdded();
        }
    }

    @FXML
    void changeDueDate() {
        BoardRow order = model.cardProperty().get().order();
        var dialog = dialogs.showModal(
                DueDateDialog.class,
                "dueDateDialog.title",
                controller -> controller.prepare(order.id(), order.dueDate()));
        if (dialog.saved()) {
            model.dueDateChanged();
        }
    }

    // Watches only while on screen: the navigator keeps the screens behind it, which need not read anything.
    private void onScreen(boolean shown) {
        if (!shown) {
            relay.unsubscribe(ordersChanged);
            return;
        }
        relay.subscribe(ordersChanged);
        if (shownBefore) {
            // Back from another screen: the order may have moved meanwhile.
            model.reload();
        }
        shownBefore = true;
    }

    private void fill(OrderCard card) {
        if (card == null) {
            return;
        }
        BoardRow order = card.order();
        title.setText(messages.get("orderCard.title", order.number().toString()));
        status.show(order.status());
        customer.setText(OrderCardViewModel.customerName(order));
        phone.setText(order.customerPhone() == null ? "" : order.customerPhone());
        showWhen(phone, order.customerPhone() != null);
        vehicle.setText(order.subjectName() == null ? messages.get("orderCard.unknown") : order.subjectName());
        dueDate.setText(dates.format(order.dueDate()));
        dueDate.getStyleClass().remove("tw-overdue");
        if (order.overdue()) {
            dueDate.getStyleClass().add("tw-overdue");
        }
        showWhen(overdue, order.overdue());
        estimate.setText(money(order.estimateTotal()));
        estimateTotal.setText(money(order.estimateTotal()));
        approval.setText(approvalText(card));
        showWhen(approval, card.approval() != null);
        complaint.setText(order.complaint());
        diagnosedBy.setText(
                card.diagnosis() == null
                        ? ""
                        : messages.get(
                                "orderCard.diagnosis.by",
                                nameOrUnknown(card.diagnosis().byName()),
                                times.format(card.diagnosis().at())));
        estimateTable.setItems(FXCollections.observableArrayList(card.items()));
        itemsTable.setItems(FXCollections.observableArrayList(card.items()));
        if (!tabChosen) {
            tabs.getSelectionModel().select(ESTIMATE_FIRST.contains(order.status()) ? diagnosisTab : itemsTab);
            tabChosen = true;
        }
    }

    private String approvalText(OrderCard card) {
        if (card.approval() == null) {
            return "";
        }
        if (OrderCardViewModel.approvedAutomatically(card)) {
            return messages.get("orderCard.approval.automatic");
        }
        return messages.get(
                "orderCard.approval.by",
                card.approval().approvedBy(),
                messages.get(
                        "order.approvalChannel." + card.approval().channel().name()));
    }

    // The way back out is on the left, as in the design; the main step comes last.
    private void showActions() {
        List<Node> buttons = new ArrayList<>();
        for (OrderAction action : model.actions()) {
            var button = new Button(messages.get("order.action." + action.name()));
            button.setOnAction(event -> run(action));
            if (action == OrderAction.CANCEL) {
                button.getStyleClass().add("danger");
                buttons.addFirst(button);
            } else {
                if (action != OrderAction.CLOSE_WITHOUT_REPAIR) {
                    button.getStyleClass().add("accent");
                }
                buttons.add(button);
            }
        }
        actionsBox.getChildren().setAll(buttons);
    }

    private void run(OrderAction action) {
        OrderCard card = model.cardProperty().get();
        switch (action) {
            case START_DIAGNOSIS -> model.startDiagnosis();
            case SUBMIT_ESTIMATE -> model.submitEstimate();
            case CLOSE_WITHOUT_REPAIR -> {
                if (dialogs.confirm("orderCard.close.confirm")) {
                    model.closeWithoutRepair();
                }
            }
            case APPROVE_ESTIMATE -> {
                var dialog = dialogs.showModal(
                        ApproveEstimateDialog.class, "approveDialog.title", controller -> controller.prepare(card));
                if (dialog.saved()) {
                    model.approved();
                }
            }
            case CANCEL -> {
                var dialog = dialogs.showModal(
                        CancelOrderDialog.class,
                        "cancelDialog.title",
                        controller -> controller.forOrder(card.order().number()));
                dialog.reason().ifPresent(model::cancel);
            }
            case HAND_OVER -> {
                if (dialogs.confirm("orderCard.handOver.confirm")) {
                    model.handOver();
                }
            }
            default -> throw new IllegalStateException("The order takes " + action + " by itself");
        }
    }

    private void changeItem(OrderCard.Item item, WorkItemAction action) {
        if (action == WorkItemAction.CANCEL && !dialogs.confirm("orderCard.item.cancel.confirm")) {
            return;
        }
        model.changeItem(item.id(), action);
    }

    private void setUpEstimateTable() {
        estimateTable
                .getColumns()
                .setAll(List.of(
                        numberColumn(estimateTable),
                        textColumn("orderCard.column.service", this::serviceName),
                        textColumn("orderCard.column.parts", this::partsText),
                        moneyColumn("orderCard.column.labour", OrderCard.Item::labour),
                        moneyColumn("orderCard.column.total", OrderCard.Item::total)));
    }

    private void setUpItemsTable() {
        TableColumn<OrderCard.Item, WorkItemStatus> statusColumn =
                new TableColumn<>(messages.get("orderCard.column.status"));
        statusColumn.setCellValueFactory(
                row -> new ReadOnlyObjectWrapper<>(row.getValue().status()));
        statusColumn.setCellFactory(column -> new TableCell<>() {
            private final StatusChip chip = new StatusChip(messages);

            @Override
            protected void updateItem(WorkItemStatus value, boolean empty) {
                super.updateItem(value, empty);
                chip.show(empty ? null : value);
                setGraphic(empty ? null : chip);
            }
        });
        TableColumn<OrderCard.Item, OrderCard.Item> actionsColumn =
                new TableColumn<>(messages.get("orderCard.column.actions"));
        actionsColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(OrderCard.Item item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || item == null ? null : itemButtons(item));
            }
        });
        itemsTable
                .getColumns()
                .setAll(List.of(
                        numberColumn(itemsTable),
                        textColumn("orderCard.column.service", this::serviceName),
                        textColumn("orderCard.column.parts", this::partsText),
                        statusColumn,
                        moneyColumn("orderCard.column.total", OrderCard.Item::total),
                        actionsColumn));
    }

    private Node itemButtons(OrderCard.Item item) {
        var buttons = new HBox(6);
        for (WorkItemAction action : model.itemActions(item)) {
            var button = new Button(messages.get("workItem.action." + action.name()));
            button.getStyleClass().add("small");
            if (action == WorkItemAction.CANCEL) {
                button.getStyleClass().add("danger");
            }
            button.setOnAction(event -> changeItem(item, action));
            buttons.getChildren().add(button);
        }
        return buttons;
    }

    private void setUpHistoryTable() {
        TableColumn<HistoryLine, String> time = new TableColumn<>(messages.get("orderCard.column.time"));
        time.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(times.format(row.getValue().at())));
        time.getStyleClass().add("tw-num");
        historyTable
                .getColumns()
                .setAll(List.of(
                        time,
                        historyColumn("orderCard.column.subject", this::subjectText),
                        historyColumn("orderCard.column.change", this::changeText),
                        historyColumn("orderCard.column.by", line -> nameOrUnknown(line.byName())),
                        historyColumn("orderCard.column.note", line -> line.note() == null ? "" : line.note())));
    }

    private String subjectText(HistoryLine line) {
        if (line.ofOrder()) {
            return messages.get("orderCard.history.order");
        }
        return messages.get(
                "orderCard.history.item",
                counts.format(line.itemNumber()),
                line.itemName() == null ? messages.get("orderCard.unknown") : line.itemName());
    }

    private String changeText(HistoryLine line) {
        OrderCard.DueDateMove move = line.dueDateMove();
        if (move != null) {
            return messages.get("orderCard.history.dueDateMoved", dates.format(move.from()), dates.format(move.to()));
        }
        String to = messages.get(line.toKey());
        return line.fromKey() == null ? to : messages.get("orderCard.history.change", messages.get(line.fromKey()), to);
    }

    private String serviceName(OrderCard.Item item) {
        return item.serviceTypeName() == null ? messages.get("orderCard.unknown") : item.serviceTypeName();
    }

    private String partsText(OrderCard.Item item) {
        if (item.parts().isEmpty()) {
            return messages.get("orderCard.parts.none");
        }
        return item.parts().stream()
                .map(part -> messages.get(
                        "orderCard.part",
                        part.spareName() == null ? messages.get("orderCard.unknown") : part.spareName(),
                        counts.format(part.quantity()),
                        money(part.unitPrice())))
                .collect(Collectors.joining("\n"));
    }

    private TableColumn<OrderCard.Item, String> numberColumn(TableView<OrderCard.Item> table) {
        TableColumn<OrderCard.Item, String> column = new TableColumn<>(messages.get("orderCard.column.number"));
        column.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(counts.format(table.getItems().indexOf(row.getValue()) + 1)));
        column.getStyleClass().add("tw-num");
        return column;
    }

    private TableColumn<OrderCard.Item, String> textColumn(String key, Function<OrderCard.Item, String> text) {
        TableColumn<OrderCard.Item, String> column = new TableColumn<>(messages.get(key));
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(text.apply(row.getValue())));
        return column;
    }

    private TableColumn<OrderCard.Item, String> moneyColumn(String key, Function<OrderCard.Item, Money> amount) {
        TableColumn<OrderCard.Item, String> column = textColumn(key, item -> money(amount.apply(item)));
        column.getStyleClass().addAll("tw-num", "tw-money");
        return column;
    }

    private TableColumn<HistoryLine, String> historyColumn(String key, Function<HistoryLine, String> text) {
        TableColumn<HistoryLine, String> column = new TableColumn<>(messages.get(key));
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(text.apply(row.getValue())));
        return column;
    }

    private String nameOrUnknown(String name) {
        return name == null ? messages.get("orderCard.unknown") : name;
    }

    private String money(Money amount) {
        return MoneyFormat.format(amount, messages.locale());
    }

    private static void showWhen(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
