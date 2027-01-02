package com.twister.desktop.order.card;

import com.twister.desktop.order.OrderReasonDialog;
import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.print.PrintPreview;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.NumberField;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.navigation.UnsavedInput;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The card of one order; see {@link OrderCardViewModel}. Other screens open it with {@code navigator.open(
 * OrderCardView.class, card -> card.show(orderId))}; its back button returns to them. While it is on screen it reads
 * the order again whenever {@link OrdersChangedRelay} reports a change of it.
 */
@FxView
public class OrderCardView implements UnsavedInput {

    // The order's own steps open on the estimate; once the work runs, the items matter most.
    private static final EnumSet<OrderStatus> ESTIMATE_FIRST =
            EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, OrderStatus.APPROVAL);
    private static final double CONTROL_GAP = 6;
    // The cell's own padding of half an em on each side, its border and a little air.
    private static final double CELL_PADDING = 24;
    private static final double NUMBER_WIDTH = 48;
    // What the service and parts columns ask for; they give it up first when the table is narrow.
    private static final double FLEXIBLE_WIDTH = 240;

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
    private Button printWork;

    @FXML
    private Button returnToDiagnosis;

    @FXML
    private Button cancelOrder;

    @FXML
    private HBox actionsBox;

    @FXML
    private Label customer;

    @FXML
    private Label phone;

    @FXML
    private Label told;

    @FXML
    private Label vehicle;

    @FXML
    private Label dueDate;

    @FXML
    private Hyperlink changeDueDate;

    @FXML
    private Label overdue;

    @FXML
    private Label totalLabel;

    @FXML
    private Label total;

    @FXML
    private Label approval;

    @FXML
    private Label approvedTotal;

    @FXML
    private Label balanceLabel;

    @FXML
    private Label balance;

    @FXML
    private Label paid;

    @FXML
    private Hyperlink recordPayment;

    @FXML
    private StackPane stepsBox;

    @FXML
    private FlowPane nextBox;

    @FXML
    private Label nextText;

    @FXML
    private Hyperlink nextLink;

    @FXML
    private Label pendingProposals;

    @FXML
    private TabPane tabs;

    @FXML
    private Tab diagnosisTab;

    @FXML
    private Tab itemsTab;

    @FXML
    private Label complaint;

    @FXML
    private VBox conditionBox;

    @FXML
    private Label condition;

    @FXML
    private VBox itemsLeftBox;

    @FXML
    private Label itemsLeft;

    @FXML
    private TextArea findings;

    @FXML
    private NumberField fee;

    @FXML
    private Label findingsLabel;

    @FXML
    private Label feeLabel;

    @FXML
    private HBox feeRow;

    @FXML
    private Label diagnosisError;

    @FXML
    private Button saveDiagnosis;

    @FXML
    private Label diagnosedBy;

    @FXML
    private Button addItem;

    @FXML
    private HBox itemsToolbar;

    @FXML
    private Button proposeExtraWork;

    @FXML
    private TableView<OrderCard.Item> estimateTable;

    @FXML
    private Label estimateTotal;

    @FXML
    private TableView<OrderCard.Item> itemsTable;

    @FXML
    private HBox paymentsToolbar;

    @FXML
    private Button correctPayment;

    @FXML
    private TableView<OrderCard.PaymentLine> paymentsTable;

    @FXML
    private TableView<HistoryLine> historyTable;

    private final StatusChip status;
    private final OrderStepper stepper;
    private final TableColumn<OrderCard.Item, OrderCard.Item> statusColumn = new TableColumn<>();
    private final TableColumn<OrderCard.Item, OrderCardViewModel.ShownItem> actionsColumn = new TableColumn<>();
    private boolean itemColumnsFitted;
    private final List<TableColumn<OrderCard.Item, String>> moneyColumns = new ArrayList<>();
    // One instance, so that the relay can tell it apart when the card leaves the screen.
    private final Consumer<Set<OrderId>> ordersChanged;
    private NextStep nextStep;
    private boolean shownBefore;
    private boolean tabChosen;

    // The card the items table shows now.
    private OrderCard shownCard;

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
        this.stepper = new OrderStepper(messages, times);
    }

    @FXML
    void initialize() {
        statusBox.getChildren().add(status);
        stepsBox.getChildren().add(stepper);
        stepsBox.visibleProperty().bind(model.cardProperty().isNotNull());
        stepsBox.managedProperty().bind(stepsBox.visibleProperty());
        // Showing the card already took ORDER_VIEW, which is all a reprint needs.
        print.disableProperty().bind(model.cardProperty().isNull());
        printWork.visibleProperty().bind(model.hasWorkReceiptProperty());
        printWork.managedProperty().bind(printWork.visibleProperty());
        setUpEstimateTable();
        setUpItemsTable();
        setUpPaymentsTable();
        setUpHistoryTable();
        historyTable.setItems(model.history());
        model.whenDiagnosisUnsaved(this::askAboutUnsavedDiagnosis);
        findings.textProperty().bindBidirectional(model.findingsProperty());
        fee.textProperty().bindBidirectional(model.feeProperty());
        fee.reportTo(model.diagnosisErrorKeyProperty(), "money.severalValues");
        var editable =
                model.mayDiagnoseProperty().and(model.diagnosisBusyProperty().not());
        findings.editableProperty().bind(editable);
        fee.editableProperty().bind(editable);
        var diagnosisFields = new FormFields(
                messages,
                diagnosisError,
                model.diagnosisErrorKeyProperty(),
                key -> key.startsWith("money.") ? fee : findings);
        diagnosisFields.field(findingsLabel, findings);
        diagnosisFields.field(feeLabel, fee, feeRow, fee.textProperty());
        saveDiagnosis.visibleProperty().bind(model.mayDiagnoseProperty());
        saveDiagnosis.managedProperty().bind(saveDiagnosis.visibleProperty());
        // Estimate jobs are added under the estimate; extra work above the items, where the repair is followed.
        addItem.visibleProperty().bind(model.itemModeProperty().isEqualTo(WorkItemDialogViewModel.Mode.ESTIMATE));
        addItem.managedProperty().bind(addItem.visibleProperty());
        proposeExtraWork
                .visibleProperty()
                .bind(model.itemModeProperty().isEqualTo(WorkItemDialogViewModel.Mode.EXTRA_WORK));
        proposeExtraWork.managedProperty().bind(proposeExtraWork.visibleProperty());
        itemsToolbar.visibleProperty().bind(proposeExtraWork.visibleProperty());
        itemsToolbar.managedProperty().bind(proposeExtraWork.visibleProperty());
        itemsTable.sceneProperty().addListener((observable, before, scene) -> fitItemColumns());
        changeDueDate.visibleProperty().bind(model.mayChangeDueDateProperty());
        recordPayment.visibleProperty().bind(model.mayTakePaymentProperty());
        recordPayment.managedProperty().bind(recordPayment.visibleProperty());
        paymentsToolbar.visibleProperty().bind(model.mayTakePaymentProperty());
        paymentsToolbar.managedProperty().bind(paymentsToolbar.visibleProperty());
        pendingProposals
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> messages.get(
                                "orderCard.extraWork.pending",
                                counts.format(model.pendingProposalsProperty().get())),
                        model.pendingProposalsProperty()));
        pendingProposals.visibleProperty().bind(model.pendingProposalsProperty().greaterThan(0));
        pendingProposals.managedProperty().bind(pendingProposals.visibleProperty());
        changeDueDate.managedProperty().bind(changeDueDate.visibleProperty());
        model.actions().addListener((ListChangeListener<OrderAction>) change -> showActions());
        // A list of actions that stays empty tells nobody.
        model.estimateBlockedProperty().addListener((observable, before, now) -> showActions());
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
        model.shortageProperty().addListener((observable, before, shortage) -> {
            if (shortage != null) {
                notifier.warning(
                        "orderCard.parts.short",
                        shortage.order().toString(),
                        shortage.parts().stream()
                                .map(part -> messages.get(
                                        "orderCard.parts.short.part", part.spareName(), part.used(), part.inStock()))
                                .collect(Collectors.joining("\n")));
            }
        });
        tabs.getSelectionModel().selectedItemProperty().addListener((observable, before, now) -> showNextLink());
        showWhen(nextBox, false);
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

    @Override
    public boolean hasUnsavedInput() {
        return model.diagnosisUnsaved();
    }

    /** Whether this card is about the order. */
    public boolean shows(OrderId id) {
        return id.equals(model.orderId());
    }

    @FXML
    void print() {
        printPreview.openAgain(model.orderId());
    }

    @FXML
    void printWork() {
        printPreview.openWorkReceipt(model.orderId());
    }

    @FXML
    void recordDiagnosis() {
        model.recordDiagnosis();
    }

    @FXML
    void addItem() {
        WorkItemDialogViewModel.Mode mode = model.itemModeProperty().get();
        if (mode == null) {
            return;
        }
        OrderId id = model.orderId();
        dialogs.showModal(
                WorkItemDialog.class,
                OrderCardViewModel.itemDialogTitleKey(mode),
                controller -> {
                    controller.prepare(id, mode);
                    controller.whenChangedMeanwhile(() -> model.changedMeanwhile(id));
                },
                closed -> closed.added().ifPresent(added -> {
                    if (mode == WorkItemDialogViewModel.Mode.EXTRA_WORK) {
                        model.extraWorkProposed(added);
                    } else {
                        model.itemAdded();
                    }
                }));
    }

    @FXML
    void changeDueDate() {
        BoardRow order = model.cardProperty().get().order();
        dialogs.showModal(
                DueDateDialog.class,
                "dueDateDialog.title",
                controller -> {
                    controller.prepare(order.id(), order.dueDate());
                    controller.whenChangedMeanwhile(() -> model.changedMeanwhile(order.id()));
                },
                closed -> {
                    if (closed.saved()) {
                        model.dueDateChanged();
                    }
                });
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
        stepper.show(OrderSteps.of(card), OrderSteps.cancellationNote(card));
        customer.setText(OrderCardViewModel.customerName(order));
        phone.setText(order.customerPhone() == null ? "" : order.customerPhone());
        showWhen(phone, order.customerPhone() != null);
        showTold(card);
        vehicle.setText(order.subjectName() == null ? messages.get("orderCard.unknown") : order.subjectName());
        dueDate.setText(dates.format(order.dueDate()));
        dueDate.getStyleClass().remove("tw-overdue");
        if (order.overdue()) {
            dueDate.getStyleClass().add("tw-overdue");
        }
        showWhen(overdue, order.overdue());
        OrderCardViewModel.Amounts amounts = OrderCardViewModel.amounts(card);
        totalLabel.setText(messages.get(card.approval() == null ? "orderCard.estimate" : "orderCard.repairTotal"));
        total.setText(money(amounts.total()));
        estimateTotal.setText(money(amounts.estimate()));
        approvedTotal.setText(
                amounts.approved() == null ? "" : messages.get("orderCard.approvedTotal", money(amounts.approved())));
        showWhen(approvedTotal, amounts.approved() != null);
        OrderCardViewModel.BalanceLine line = OrderCardViewModel.balanceLine(order);
        balanceLabel.setText(messages.get(line.key()));
        balance.setText(money(line.amount()));
        // Next to a debt only: otherwise the amount above says it.
        boolean partlyPaid = order.balance().isOwed() && !order.balance().paid().equals(Money.ZERO);
        paid.setText(
                partlyPaid
                        ? messages.get(
                                "orderCard.balance.partlyPaid",
                                money(order.balance().paid()))
                        : "");
        showWhen(paid, partlyPaid);
        // Only what was paid can be taken back.
        correctPayment.setDisable(order.balance().paid().equals(Money.ZERO));
        paymentsTable.setItems(FXCollections.observableArrayList(card.payments()));
        approval.setText(card.approval() == null ? "" : approvalText(card.approval()));
        showWhen(approval, card.approval() != null);
        complaint.setText(order.complaint());
        condition.setText(card.intake().condition());
        showWhen(conditionBox, card.intake().condition() != null);
        itemsLeft.setText(card.intake().itemsLeft());
        showWhen(itemsLeftBox, card.intake().itemsLeft() != null);
        diagnosedBy.setText(
                card.diagnosis() == null
                        ? ""
                        : messages.get(
                                "orderCard.diagnosis.by",
                                nameOrUnknown(card.diagnosis().byName()),
                                times.format(card.diagnosis().at())));
        estimateTable.setItems(FXCollections.observableArrayList(OrderCardViewModel.estimateItems(card)));
        // Set together with the rows: the item controls take the order and its version from this card.
        shownCard = card;
        itemsTable.setItems(FXCollections.observableArrayList(card.items()));
        fitMoneyColumns(card);
        showNextStep(NextStep.of(card));
        if (!tabChosen) {
            tabs.getSelectionModel().select(ESTIMATE_FIRST.contains(order.status()) ? diagnosisTab : itemsTab);
            tabChosen = true;
        }
    }

    // While the vehicle waits: afterwards the history is enough.
    private void showTold(OrderCard card) {
        boolean waits = card.order().status() == OrderStatus.READY;
        showWhen(told, waits);
        if (!waits) {
            return;
        }
        if (card.order().toldAt() == null) {
            told.setText(messages.get("orderCard.told.none"));
            return;
        }
        OrderCard.Told last = card.told().getLast();
        told.setText(messages.get(
                "orderCard.told",
                times.format(last.at()),
                messages.get("order.contactChannel." + last.channel().name())));
    }

    private void showNextStep(NextStep next) {
        nextStep = next;
        showWhen(nextBox, next != null);
        nextBox.getChildren().removeIf(node -> node.getStyleClass().contains("tw-next-condition"));
        if (next == null) {
            return;
        }
        nextText.setText(messages.get(
                next.key(), next.args().stream().map(counts::format).toArray()));
        int before = nextBox.getChildren().indexOf(nextLink);
        for (NextStep.Condition condition : next.conditions()) {
            var line = new Label(
                    messages.get(condition.key()), new FontIcon(condition.met() ? "fth-check-circle" : "fth-circle"));
            line.getStyleClass().addAll("tw-next-condition", condition.met() ? "tw-next-met" : "tw-next-missing");
            line.setAccessibleText(messages.get(
                    condition.met() ? "orderCard.next.met" : "orderCard.next.notMet", messages.get(condition.key())));
            nextBox.getChildren().add(before++, line);
        }
        showNextLink();
    }

    // Only for who may take the step, and not when they are there already.
    private void showNextLink() {
        String key = switch (nextStep == null ? NextStep.Target.HEADER : nextStep.target()) {
            case HEADER -> null;
            case FINDINGS -> model.mayDiagnoseProperty().get() ? "orderCard.next.toFindings" : null;
            case NEW_ITEM -> model.mayDiagnoseProperty().get() ? "orderCard.item.add" : null;
            case WORK_ITEMS -> itemsTab.isSelected() ? null : "orderCard.next.toItems";
        };
        nextLink.setText(key == null ? "" : messages.get(key));
        nextLink.setVisited(false);
        showWhen(nextLink, key != null);
    }

    @FXML
    void followNext() {
        switch (nextStep.target()) {
            case FINDINGS -> {
                tabs.getSelectionModel().select(diagnosisTab);
                findings.requestFocus();
            }
            case NEW_ITEM -> addItem();
            case WORK_ITEMS -> tabs.getSelectionModel().select(itemsTab);
            case HEADER -> {}
        }
    }

    // The same words for the estimate and for an extra work item.
    private String approvalText(OrderCard.EstimateApproval approval) {
        if (approval.channel() == ApprovalChannel.AUTOMATIC) {
            return messages.get("orderCard.approval.automatic");
        }
        return messages.get(
                "orderCard.approval.by",
                approval.approvedBy(),
                messages.get("order.approvalChannel." + approval.channel().name()));
    }

    // An extra work item's approval, in full: how and by whom, then who recorded it and when.
    private String itemApprovalText(OrderCard.EstimateApproval approval) {
        return approvalText(approval) + "\n"
                + messages.get(
                        "orderCard.approval.recorded",
                        nameOrUnknown(approval.recordedByName()),
                        times.format(approval.at()));
    }

    // The steps of the work, the main one last; cancelling and going back are apart from them.
    private void showActions() {
        showWhen(returnToDiagnosis, model.actions().contains(OrderAction.RETURN_TO_DIAGNOSIS));
        showWhen(cancelOrder, model.actions().contains(OrderAction.CANCEL));
        List<Node> buttons = new ArrayList<>();
        if (model.mayTellCustomerProperty().get()) {
            buttons.add(tellButton());
        }
        for (OrderAction action : model.actions()) {
            if (action == OrderAction.CANCEL || action == OrderAction.RETURN_TO_DIAGNOSIS) {
                continue;
            }
            var button = new Button(messages.get("order.action." + action.name()));
            button.setOnAction(event -> run(action));
            if (action != OrderAction.CLOSE_WITHOUT_REPAIR && action != OrderAction.DECLINE_ESTIMATE) {
                button.getStyleClass().add("accent");
            }
            buttons.add(button);
        }
        if (model.estimateBlockedProperty().get()) {
            // In its place already, so that the way on is in sight; the line of the next step says what is missing.
            var submit = new Button(messages.get("order.action." + OrderAction.SUBMIT_ESTIMATE.name()));
            submit.getStyleClass().add("accent");
            submit.setDisable(true);
            buttons.add(submit);
        }
        actionsBox.getChildren().setAll(buttons);
    }

    private MenuButton tellButton() {
        var copy = new MenuItem(messages.get("orderCard.tell.copy"), new FontIcon("fth-copy"));
        copy.setOnAction(event -> copyReadyMessage());
        var called = new MenuItem(messages.get("orderCard.tell.called"), new FontIcon("fth-phone"));
        called.setOnAction(event -> model.customerTold(ContactChannel.PHONE));
        var tell = new MenuButton(messages.get("orderCard.tell"), null, copy, called);
        tell.setId("tellCustomer");
        return tell;
    }

    private void copyReadyMessage() {
        var message = new ClipboardContent();
        message.putString(ReadyMessage.of(model.cardProperty().get().order(), messages));
        if (Clipboard.getSystemClipboard().setContent(message)) {
            model.customerTold(ContactChannel.MESSENGER);
        } else {
            notifier.error("orderCard.tell.copyFailed");
        }
    }

    @FXML
    void returnToDiagnosis() {
        run(OrderAction.RETURN_TO_DIAGNOSIS);
    }

    @FXML
    void cancelOrder() {
        run(OrderAction.CANCEL);
    }

    private void run(OrderAction action) {
        OrderCard card = model.cardProperty().get();
        switch (action) {
            case START_DIAGNOSIS -> model.startDiagnosis();
            case SUBMIT_ESTIMATE -> model.submitEstimate();
            case CLOSE_WITHOUT_REPAIR -> {
                if (dialogs.confirm(
                        "orderCard.close.confirm", "orderCard.close.confirm.do", "orderCard.close.confirm.leave")) {
                    model.closeWithoutRepair();
                }
            }
            case DECLINE_ESTIMATE -> {
                dialogs.showModal(
                        OrderReasonDialog.class,
                        "declineEstimateDialog.title",
                        controller ->
                                controller.forDeclinedEstimate(card.order().number()),
                        closed -> closed.reason()
                                .ifPresent(reason ->
                                        model.declineEstimate(card.order().version(), reason)));
            }
            case RETURN_TO_DIAGNOSIS -> {
                dialogs.showModal(
                        OrderReasonDialog.class,
                        "returnToDiagnosisDialog.title",
                        controller -> controller.forReturnToDiagnosis(
                                card.order().number(), card.order().status()),
                        closed -> closed.reason()
                                .ifPresent(reason ->
                                        model.returnToDiagnosis(card.order().version(), reason)));
            }
            case APPROVE_ESTIMATE -> {
                dialogs.showModal(
                        ApproveEstimateDialog.class,
                        "approveDialog.title",
                        controller -> {
                            controller.prepare(card);
                            controller.whenChangedMeanwhile(
                                    () -> model.changedMeanwhile(card.order().id()));
                        },
                        closed -> {
                            if (closed.saved()) {
                                model.approved();
                            }
                        });
            }
            case CANCEL -> model.endDiagnosis(this::askReasonAndCancel);
            case HAND_OVER -> {
                takeMoney(PaymentDialogViewModel.Mode.HAND_OVER, () -> {
                    model.handedOver();
                    offerWorkReceipt(card.order().id());
                });
            }
            default -> throw new IllegalStateException("The order takes " + action + " by itself");
        }
    }

    private void askReasonAndCancel() {
        BoardRow order = model.cardProperty().get().order();
        dialogs.showModal(
                OrderReasonDialog.class,
                "cancelDialog.title",
                controller -> controller.forOrder(order.number(), order.status()),
                closed -> closed.reason().ifPresent(reason -> model.cancel(order.version(), reason)));
    }

    @FXML
    void recordPayment() {
        takeMoney(PaymentDialogViewModel.Mode.PAYMENT, model::paymentRecorded);
    }

    @FXML
    void correctPayment() {
        takeMoney(PaymentDialogViewModel.Mode.CORRECTION, model::paymentRecorded);
    }

    // The customer leaves with the slip of the workshop's terminal and this receipt.
    private void offerWorkReceipt(OrderId id) {
        if (dialogs.confirm("print.work.offer", "print.work.offer.do", "print.work.offer.leave")) {
            printPreview.openWorkReceipt(id);
        }
    }

    private void takeMoney(PaymentDialogViewModel.Mode mode, Runnable onSaved) {
        OrderCard card = model.cardProperty().get();
        dialogs.showModal(
                PaymentDialog.class,
                "paymentDialog.title." + mode.name(),
                controller -> {
                    controller.prepare(mode, card);
                    controller.whenChangedMeanwhile(
                            () -> model.changedMeanwhile(card.order().id()));
                },
                closed -> {
                    if (closed.saved()) {
                        onSaved.run();
                    }
                });
    }

    private OrderCardViewModel.UnsavedDiagnosis askAboutUnsavedDiagnosis() {
        String save = "orderCard.diagnosis.unsaved.save";
        String discard = "orderCard.diagnosis.unsaved.discard";
        String chosen =
                dialogs.choose("orderCard.diagnosis.unsaved", save, discard).orElse("");
        if (chosen.equals(save)) {
            return OrderCardViewModel.UnsavedDiagnosis.SAVE;
        }
        return chosen.equals(discard)
                ? OrderCardViewModel.UnsavedDiagnosis.DISCARD
                : OrderCardViewModel.UnsavedDiagnosis.KEEP_EDITING;
    }

    private void approveExtraWork(OrderCard.Item item) {
        OrderCard card = model.cardProperty().get();
        dialogs.showModal(
                ApproveEstimateDialog.class,
                "approveDialog.extraWork.title",
                controller -> controller.prepareExtraWork(card, item),
                closed -> {
                    if (closed.saved()) {
                        model.extraWorkApproved();
                    }
                });
    }

    private void declineExtraWork(OrderCard.Item item) {
        OrderId id = model.orderId();
        dialogs.showModal(
                DeclineExtraWorkDialog.class,
                "declineDialog.title",
                controller -> controller.prepare(id, item),
                closed -> {
                    if (closed.saved()) {
                        model.extraWorkDeclined();
                    }
                });
    }

    private void changeItem(OrderCardViewModel.ShownItem shown, WorkItemAction action) {
        if (action == WorkItemAction.REOPEN) {
            dialogs.showModal(
                    OrderReasonDialog.class,
                    "reopenItemDialog.title",
                    controller -> controller.forReopenedItem(serviceName(shown.item())),
                    closed -> closed.reason().ifPresent(reason -> model.reopenItem(shown, reason)));
            return;
        }
        if (action == WorkItemAction.CANCEL
                && !dialogs.confirm(
                        "orderCard.item.cancel.confirm",
                        "orderCard.item.cancel.confirm.do",
                        "orderCard.item.cancel.confirm.leave")) {
            return;
        }
        model.changeItem(shown, action);
    }

    private void setUpEstimateTable() {
        estimateTable
                .getColumns()
                .setAll(List.of(
                        numberColumn(estimateTable),
                        flexibleColumn("orderCard.column.service", this::estimatedServiceName),
                        flexibleColumn("orderCard.column.parts", this::partsText),
                        moneyColumn("orderCard.column.labour", OrderCard.Item::labour),
                        moneyColumn("orderCard.column.total", OrderCard.Item::total)));
    }

    private void setUpItemsTable() {
        statusColumn.setText(messages.get("orderCard.column.status"));
        // The cells hold the whole item; it sorts by its status.
        statusColumn.setComparator(Comparator.comparing(OrderCard.Item::status));
        statusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        statusColumn.setCellFactory(column -> new TableCell<>() {
            private final StatusChip chip = new StatusChip(messages);

            @Override
            protected void updateItem(OrderCard.Item item, boolean empty) {
                super.updateItem(item, empty);
                boolean shown = !empty && item != null;
                chip.show(shown ? item.status() : null);
                // Extra work carries its own approval; the chip tells it on hover.
                chip.setTooltip(
                        shown && item.approval() != null ? new Tooltip(itemApprovalText(item.approval())) : null);
                setGraphic(shown ? chip : null);
            }
        });
        actionsColumn.setText(messages.get("orderCard.column.actions"));
        actionsColumn.setSortable(false);
        // The cell holds the item with its card's version, so a refresh that only moves the version renders it anew.
        actionsColumn.setCellValueFactory(
                row -> new ReadOnlyObjectWrapper<>(OrderCardViewModel.ShownItem.on(shownCard, row.getValue())));
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(OrderCardViewModel.ShownItem shown, boolean empty) {
                super.updateItem(shown, empty);
                setGraphic(empty || shown == null ? null : itemControls(shown));
            }
        });
        itemsTable
                .getColumns()
                .setAll(List.of(
                        numberColumn(itemsTable),
                        flexibleColumn("orderCard.column.service", this::serviceName),
                        flexibleColumn("orderCard.column.parts", this::partsText),
                        statusColumn,
                        moneyColumn("orderCard.column.total", OrderCard.Item::total),
                        actionsColumn));
    }

    // One control in sight and the rest in a menu, as the view model splits them.
    private Node itemControls(OrderCardViewModel.ShownItem shown) {
        OrderCard.Item item = shown.item();
        OrderCardViewModel.ItemControls controls = model.itemControls(item);
        var box = new HBox(CONTROL_GAP);
        box.setAlignment(Pos.CENTER_LEFT);
        if (controls.decision()) {
            box.getChildren().add(decisionButton(item));
        } else if (controls.primary() != null) {
            WorkItemAction action = controls.primary();
            var button = primaryButton(action);
            button.setOnAction(event -> changeItem(shown, action));
            box.getChildren().add(button);
        }
        if (!controls.more().isEmpty()) {
            var more = moreButton();
            for (WorkItemAction action : controls.more()) {
                var entry = new MenuItem(messages.get("workItem.action." + action.name()));
                if (action == WorkItemAction.CANCEL) {
                    entry.getStyleClass().add("tw-danger-item");
                }
                entry.setOnAction(event -> changeItem(shown, action));
                more.getItems().add(entry);
            }
            box.getChildren().add(more);
        }
        return box;
    }

    // The customer's decision on proposed extra work; null opens nothing, as the probe for the column width uses it.
    private MenuButton decisionButton(OrderCard.Item item) {
        var approve = new MenuItem(messages.get("orderCard.extraWork.approve"));
        var decline = new MenuItem(messages.get("orderCard.extraWork.decline"));
        if (item != null) {
            approve.setOnAction(event -> approveExtraWork(item));
            decline.setOnAction(event -> declineExtraWork(item));
        }
        var decision = new MenuButton(messages.get("orderCard.extraWork.decision"), null, approve, decline);
        decision.getStyleClass().addAll("small", "accent");
        decision.setMinWidth(Region.USE_PREF_SIZE);
        return decision;
    }

    private Button primaryButton(WorkItemAction action) {
        var button = new Button(messages.get("workItem.action." + action.name()));
        button.getStyleClass().add("small");
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
    }

    private MenuButton moreButton() {
        String label = messages.get("orderCard.item.more");
        var more = new MenuButton(null, new FontIcon(Feather.MORE_HORIZONTAL));
        more.getStyleClass().addAll("small", "no-arrow");
        more.setMinWidth(Region.USE_PREF_SIZE);
        more.setTooltip(new Tooltip(label));
        more.setAccessibleText(label);
        return more;
    }

    /**
     * Makes the status and actions columns as wide as their widest content in the selected language, so that a chip
     * or a control is never cut; the service and parts columns take what is left. Measured once the table is in a
     * scene, with its stylesheets, on nodes of the same kind the cells show.
     */
    private void fitItemColumns() {
        Scene scene = itemsTable.getScene();
        if (scene == null || itemColumnsFitted) {
            return;
        }
        itemColumnsFitted = true;
        OrderCard card = model.cardProperty().get();
        if (card != null) {
            fitMoneyColumns(card);
        }
        List<StatusChip> chips = Arrays.stream(WorkItemStatus.values())
                .map(value -> {
                    var chip = new StatusChip(messages);
                    chip.show(value);
                    return chip;
                })
                .toList();
        List<Region> primaries = new ArrayList<>();
        primaries.add(decisionButton(null));
        Stream.of(WorkItemAction.START, WorkItemAction.PARTS_ARRIVED, WorkItemAction.FINISH)
                .map(this::primaryButton)
                .forEach(primaries::add);
        var more = moreButton();
        var probe = new VBox();
        probe.getChildren().addAll(chips);
        probe.getChildren().addAll(primaries);
        probe.getChildren().add(more);
        styleApart(probe, scene);
        double chip =
                chips.stream().mapToDouble(node -> node.prefWidth(-1)).max().orElse(0);
        double primary =
                primaries.stream().mapToDouble(node -> node.prefWidth(-1)).max().orElse(0);
        double status = Math.ceil(chip + CELL_PADDING);
        double actions = Math.ceil(primary + CONTROL_GAP + more.prefWidth(-1) + CELL_PADDING);
        statusColumn.setMinWidth(status);
        statusColumn.setPrefWidth(status);
        actionsColumn.setMinWidth(actions);
        actionsColumn.setPrefWidth(actions);
    }

    private void setUpPaymentsTable() {
        TableColumn<OrderCard.PaymentLine, String> time =
                paymentColumn("orderCard.column.time", line -> times.format(line.at()));
        time.getStyleClass().add("tw-num");
        // The sign tells an amount taken back apart even where the kind is not read.
        TableColumn<OrderCard.PaymentLine, String> amount = paymentColumn(
                "orderCard.column.amount",
                line -> line.kind() == PaymentKind.CORRECTION
                        ? messages.get("orderCard.payment.takenBack", money(line.amount()))
                        : money(line.amount()));
        amount.getStyleClass().addAll("tw-num", "tw-money");
        paymentsTable
                .getColumns()
                .setAll(List.of(
                        time,
                        paymentColumn(
                                "orderCard.column.kind",
                                line -> messages.get(
                                        "payment.kind." + line.kind().name())),
                        amount,
                        paymentColumn(
                                "orderCard.column.method",
                                line -> messages.get(
                                        "payment.method." + line.method().name())),
                        paymentColumn(
                                "orderCard.column.receiptNumber",
                                line -> line.receiptNumber() == null ? "" : line.receiptNumber()),
                        paymentColumn("orderCard.column.by", line -> nameOrUnknown(line.byName())),
                        paymentColumn("orderCard.column.note", line -> line.note() == null ? "" : line.note())));
    }

    private TableColumn<OrderCard.PaymentLine, String> paymentColumn(
            String key, Function<OrderCard.PaymentLine, String> text) {
        TableColumn<OrderCard.PaymentLine, String> column = new TableColumn<>(messages.get(key));
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(text.apply(row.getValue())));
        // The entries stand in the order they were made.
        column.setSortable(false);
        return column;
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
        OrderCard.EarlierDiagnosis earlier = line.earlierDiagnosis();
        if (earlier != null) {
            OrderCard.Diagnosis before = earlier.before();
            return messages.get(
                    "orderCard.history.diagnosisChanged",
                    money(before.fee()),
                    nameOrUnknown(before.byName()),
                    times.format(before.at()));
        }
        if (line.told() != null) {
            return messages.get(
                    "orderCard.history.told",
                    messages.get("order.contactChannel." + line.told().channel().name()));
        }
        String to = messages.get(line.toKey());
        return line.fromKey() == null ? to : messages.get("orderCard.history.change", messages.get(line.fromKey()), to);
    }

    private String serviceName(OrderCard.Item item) {
        return item.serviceTypeName() == null ? messages.get("orderCard.unknown") : item.serviceTypeName();
    }

    // The estimate has no status column, and a cancelled job does not count in the total below it.
    private String estimatedServiceName(OrderCard.Item item) {
        return item.status() == WorkItemStatus.CANCELLED
                ? messages.get("orderCard.estimate.cancelledItem", serviceName(item))
                : serviceName(item);
    }

    private String partsText(OrderCard.Item item) {
        return item.parts().isEmpty() ? messages.get("orderCard.parts.none") : ItemParts.text(item, messages);
    }

    private TableColumn<OrderCard.Item, String> numberColumn(TableView<OrderCard.Item> table) {
        TableColumn<OrderCard.Item, String> column = new TableColumn<>(messages.get("orderCard.column.number"));
        column.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(counts.format(table.getItems().indexOf(row.getValue()) + 1)));
        column.getStyleClass().add("tw-num");
        // A few digits: the width goes to the service and the parts.
        column.setMinWidth(NUMBER_WIDTH * 0.75);
        column.setPrefWidth(NUMBER_WIDTH);
        column.setMaxWidth(NUMBER_WIDTH * 1.5);
        return column;
    }

    private TableColumn<OrderCard.Item, String> textColumn(String key, Function<OrderCard.Item, String> text) {
        TableColumn<OrderCard.Item, String> column = new TableColumn<>(messages.get(key));
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(text.apply(row.getValue())));
        return column;
    }

    // Amounts are never cut, as a sum with an ellipsis reads as another sum: the money columns fit the largest one.
    private void fitMoneyColumns(OrderCard card) {
        Scene scene = itemsTable.getScene();
        if (scene == null) {
            return;
        }
        List<Label> amounts = Stream.concat(
                        Stream.of(card.order().estimateTotal()),
                        card.items().stream().flatMap(item -> Stream.of(item.labour(), item.total())))
                .map(amount -> {
                    var label = new Label(money(amount));
                    label.getStyleClass().add("tw-num");
                    return label;
                })
                .toList();
        var probe = new VBox();
        probe.getChildren().addAll(amounts);
        styleApart(probe, scene);
        double widest =
                amounts.stream().mapToDouble(label -> label.prefWidth(-1)).max().orElse(0);
        moneyColumns.forEach(column -> column.setMinWidth(Math.ceil(widest + CELL_PADDING)));
    }

    // Gives the nodes the styles of the scene without showing them, so that they can be measured.
    private static void styleApart(Parent probe, Scene like) {
        var apart = new Scene(new Group(probe));
        apart.getStylesheets().setAll(like.getStylesheets());
        probe.applyCss();
    }

    // A flexible column of text: when the column is too narrow, the whole text is in the tooltip.
    private TableColumn<OrderCard.Item, String> flexibleColumn(String key, Function<OrderCard.Item, String> text) {
        TableColumn<OrderCard.Item, String> column = textColumn(key, text);
        column.setPrefWidth(FLEXIBLE_WIDTH);
        column.setCellFactory(view -> new TableCell<>() {
            private final Tooltip whole = new Tooltip();

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty ? null : value);
                whole.setText(value);
            }

            @Override
            protected void layoutChildren() {
                super.layoutChildren();
                boolean cut = getText() != null
                        && lookup(".text") instanceof Text shown
                        && !getText().equals(shown.getText());
                if (cut != (getTooltip() != null)) {
                    setTooltip(cut ? whole : null);
                }
            }
        });
        return column;
    }

    private TableColumn<OrderCard.Item, String> moneyColumn(String key, Function<OrderCard.Item, Money> amount) {
        TableColumn<OrderCard.Item, String> column = textColumn(key, item -> money(amount.apply(item)));
        moneyColumns.add(column);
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
