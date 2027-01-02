package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.Balance;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.CancelOrderHandler;
import com.twister.workflow.order.ChangeWorkItemStatus;
import com.twister.workflow.order.ChangeWorkItemStatusHandler;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.CloseWithoutRepairHandler;
import com.twister.workflow.order.DeclineEstimate;
import com.twister.workflow.order.DeclineEstimateHandler;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OpenOrderHandler;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.RecordCustomerTold;
import com.twister.workflow.order.RecordCustomerToldHandler;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.RecordDiagnosisHandler;
import com.twister.workflow.order.ReopenWorkItem;
import com.twister.workflow.order.ReopenWorkItemHandler;
import com.twister.workflow.order.ReturnToDiagnosis;
import com.twister.workflow.order.ReturnToDiagnosisHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.StartDiagnosisHandler;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.SubmitEstimateHandler;
import com.twister.workflow.print.WorkReceipt;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.stock.PartShortage;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * One order on its card: the header with the actions the signed-in person may take now, the diagnosis with the
 * estimate, the work items and the history. An action is offered only when the order allows it now and the person's
 * roles allow it (tw-docs/adr/0010); the use case checks both again. After every action the card is read again.
 *
 * <p>During the repair the mechanic proposes extra work and the front desk records the customer's decision on it; the
 * aggregate does not list these decisions among the item's actions, so the card offers them by itself.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class OrderCardViewModel {

    /** What each action of the header needs; the actions the order takes by itself are never offered. */
    private static final Map<OrderAction, Permission> NEEDS = new EnumMap<>(Map.of(
            OrderAction.START_DIAGNOSIS, Permission.ORDER_DIAGNOSE,
            OrderAction.SUBMIT_ESTIMATE, Permission.ORDER_DIAGNOSE,
            OrderAction.CLOSE_WITHOUT_REPAIR, Permission.ORDER_DIAGNOSE,
            OrderAction.RETURN_TO_DIAGNOSIS, Permission.ORDER_RETURN_TO_DIAGNOSIS,
            OrderAction.APPROVE_ESTIMATE, Permission.ORDER_APPROVE_ESTIMATE,
            OrderAction.DECLINE_ESTIMATE, Permission.ORDER_APPROVE_ESTIMATE,
            OrderAction.CANCEL, Permission.ORDER_CANCEL,
            OrderAction.HAND_OVER, Permission.ORDER_HAND_OVER));

    /** While the work runs, extra work may be proposed and decided on. */
    private static final Set<OrderStatus> IN_REPAIR =
            EnumSet.of(OrderStatus.IN_PROGRESS, OrderStatus.WAITING_FOR_PARTS);

    /** The item statuses that count in the total, as {@code WorkItem.isActive} says. */
    private static final Set<WorkItemStatus> ACTIVE = EnumSet.of(
            WorkItemStatus.CREATED, WorkItemStatus.WAITING_FOR_PARTS, WorkItemStatus.IN_PROGRESS, WorkItemStatus.DONE);

    private static final Set<OrderStatus> DONE =
            EnumSet.of(OrderStatus.READY, OrderStatus.HANDED_OVER, OrderStatus.CANCELLED);

    private static final String DIAGNOSIS_CHANGED = "order.diagnosis.changed";

    private static final Set<Permission> ASKED = Stream.concat(
                    NEEDS.values().stream(),
                    Stream.of(Permission.ORDER_ACCEPT, Permission.WORK_ITEM_CHANGE, Permission.ORDER_TAKE_PAYMENT))
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(Permission.class)));

    private final OpenOrderHandler openOrder;
    private final StartDiagnosisHandler startDiagnosis;
    private final RecordDiagnosisHandler recordDiagnosis;
    private final SubmitEstimateHandler submitEstimate;
    private final CloseWithoutRepairHandler closeWithoutRepair;
    private final DeclineEstimateHandler declineEstimate;
    private final ReturnToDiagnosisHandler returnToDiagnosis;
    private final CancelOrderHandler cancel;
    private final ChangeWorkItemStatusHandler changeWorkItem;
    private final ReopenWorkItemHandler reopenWorkItem;
    private final RecordCustomerToldHandler recordTold;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Background background;
    private final Locale locale;

    private final ReadOnlyObjectWrapper<OrderCard> card = new ReadOnlyObjectWrapper<>();
    private final ObservableList<OrderAction> actions = FXCollections.observableArrayList();
    private final ObservableList<HistoryLine> history = FXCollections.observableArrayList();
    private final ReadOnlyBooleanWrapper mayDiagnose = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper estimateBlocked = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper diagnosisBusy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayChangeDueDate = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayChangeItems = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<WorkItemDialogViewModel.Mode> itemMode = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyBooleanWrapper mayTellCustomer = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper hasWorkReceipt = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayTakePayment = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayDecideExtraWork = new ReadOnlyBooleanWrapper();
    private final ReadOnlyIntegerWrapper pendingProposals = new ReadOnlyIntegerWrapper();
    private final StringProperty findings = new SimpleStringProperty("");
    private final StringProperty fee = new SimpleStringProperty("");
    private final StringProperty diagnosisErrorKey = new SimpleStringProperty();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<Shortage> shortage = new ReadOnlyObjectWrapper<>();
    private OrderId orderId;
    private OrderCard.Diagnosis shownDiagnosis;
    private int shownDiagnosisVersion;
    private Draft storing;
    // Opening the order shows the stored report; a refresh behind the person's back leaves what is typed.
    private boolean openedAnew;
    private Supplier<UnsavedDiagnosis> askAboutUnsaved = () -> UnsavedDiagnosis.KEEP_EDITING;
    // Reads overlap when an action and a change announced by another screen arrive together; the latest one wins.
    private int latestLoad;

    public OrderCardViewModel(
            OpenOrderHandler openOrder,
            StartDiagnosisHandler startDiagnosis,
            RecordDiagnosisHandler recordDiagnosis,
            SubmitEstimateHandler submitEstimate,
            CloseWithoutRepairHandler closeWithoutRepair,
            DeclineEstimateHandler declineEstimate,
            ReturnToDiagnosisHandler returnToDiagnosis,
            CancelOrderHandler cancel,
            ChangeWorkItemStatusHandler changeWorkItem,
            ReopenWorkItemHandler reopenWorkItem,
            RecordCustomerToldHandler recordTold,
            CurrentActor actor,
            AccessPolicy access,
            Background background,
            FxMessages messages) {
        this.openOrder = openOrder;
        this.startDiagnosis = startDiagnosis;
        this.recordDiagnosis = recordDiagnosis;
        this.submitEstimate = submitEstimate;
        this.closeWithoutRepair = closeWithoutRepair;
        this.declineEstimate = declineEstimate;
        this.returnToDiagnosis = returnToDiagnosis;
        this.cancel = cancel;
        this.changeWorkItem = changeWorkItem;
        this.reopenWorkItem = reopenWorkItem;
        this.recordTold = recordTold;
        this.actor = actor;
        this.access = access;
        this.background = background;
        this.locale = messages.locale();
    }

    /** Shows this order. */
    public void open(OrderId id) {
        orderId = Objects.requireNonNull(id, "id");
        shownDiagnosis = null;
        shownDiagnosisVersion = 0;
        openedAnew = true;
        load();
    }

    /** Reads the order again, for example when the card comes back on screen. */
    public void reload() {
        if (orderId != null) {
            openedAnew = true;
            load();
        }
    }

    /** Reads the order again if it is one of the orders another screen or person changed. */
    public void ordersChanged(Set<OrderId> changed) {
        if (orderId != null && changed.contains(orderId)) {
            load();
        }
    }

    public void startDiagnosis() {
        act(id -> startDiagnosis.handle(new StartDiagnosis(id)), loaded -> {});
    }

    /** What to do with findings or a fee that are not stored when the diagnosis is about to end. */
    public enum UnsavedDiagnosis {
        SAVE,
        DISCARD,
        KEEP_EDITING
    }

    /**
     * Asked before a step that ends the diagnosis while something typed is not stored, as it could not be stored any
     * more afterwards. Without it such a step does nothing.
     */
    public void whenDiagnosisUnsaved(Supplier<UnsavedDiagnosis> ask) {
        askAboutUnsaved = Objects.requireNonNull(ask, "ask");
    }

    /** Stores the findings and the fee as typed; a blank fee is no fee. */
    public void recordDiagnosis() {
        recordDiagnosis(draft(), () -> doneKey.set("orderCard.diagnosis.saved"));
    }

    private void recordDiagnosis(Draft draft, Runnable onStored) {
        if (diagnosisBusy.get()) {
            return;
        }
        Optional<Money> charged = feeOf(draft.fee());
        diagnosisErrorKey.set(null);
        if (charged.isEmpty()) {
            diagnosisErrorKey.set("money.invalid");
            return;
        }
        if (Money.LIMIT.isLessThan(charged.get())) {
            diagnosisErrorKey.set("money.tooLarge");
            return;
        }
        if (draft.findings().isBlank()) {
            diagnosisErrorKey.set("order.diagnosis.empty");
            return;
        }
        storing = draft;
        actOnDiagnosis(
                id -> recordDiagnosis.handle(new RecordDiagnosis(id, draft.seen(), draft.findings(), charged.get())),
                loaded -> {
                    // A refresh of the card may still be on its way; what it brings is stored here already, so it
                    // leaves alone what is typed from now on.
                    if (loaded.card().order().id().equals(orderId)) {
                        takeDiagnosis(loaded.card());
                    }
                    onStored.run();
                });
    }

    private Optional<Money> feeOf(String typed) {
        return typed.isBlank() ? Optional.of(Money.ZERO) : MoneyFormat.parse(typed, locale);
    }

    /**
     * Runs the step once nothing typed would be lost by it, see {@link #whenDiagnosisUnsaved}. A refused save or step
     * keeps the order in the diagnosis and the typing on the card.
     */
    public void endDiagnosis(Runnable step) {
        if (diagnosisBusy.get()) {
            return;
        }
        if (!diagnosisUnsaved()) {
            step.run();
            return;
        }
        // A refresh may replace the fields while the question is open; what was asked about is what gets stored.
        Draft asked = draft();
        switch (askAboutUnsaved.get()) {
            case SAVE -> recordDiagnosis(asked, step);
            case DISCARD -> step.run();
            case KEEP_EDITING -> {}
        }
    }

    // Nothing may be typed or started meanwhile: the answer replaces the fields or ends the diagnosis.
    private void actOnDiagnosis(Consumer<OrderId> work, Consumer<Loaded> onDone) {
        if (diagnosisBusy.get()) {
            return;
        }
        diagnosisBusy.set(true);
        act(
                work,
                loaded -> {
                    diagnosisBusy.set(false);
                    onDone.accept(loaded);
                },
                () -> diagnosisBusy.set(false));
    }

    /** Whether findings or a fee are typed that are not stored. */
    public boolean diagnosisUnsaved() {
        if (!mayDiagnose.get()) {
            return false;
        }
        String storedFindings = shownDiagnosis == null ? "" : shownDiagnosis.findings();
        Money storedFee = shownDiagnosis == null ? Money.ZERO : shownDiagnosis.fee();
        return !findings.get().strip().equals(storedFindings.strip())
                || !feeOf(fee.get()).equals(Optional.of(storedFee));
    }

    private Draft draft() {
        return new Draft(findings.get(), fee.get(), shownDiagnosis, shownDiagnosisVersion);
    }

    private void takeDiagnosis(OrderCard read) {
        shownDiagnosis = read.diagnosis();
        shownDiagnosisVersion = read.diagnosisVersion();
        openedAnew = false;
        showStoredDiagnosis();
    }

    private void showStoredDiagnosis() {
        diagnosisErrorKey.set(null);
        findings.set(shownDiagnosis == null ? "" : shownDiagnosis.findings());
        fee.set(shownDiagnosis == null ? "" : MoneyFormat.format(shownDiagnosis.fee(), locale));
    }

    /** Sends the estimate to the customer; below the workshop's threshold it is approved at once. */
    public void submitEstimate() {
        endDiagnosis(() -> actOnDiagnosis(id -> submitEstimate.handle(new SubmitEstimate(id)), loaded -> {
            if (approvedAutomatically(loaded.card())) {
                doneKey.set("orderCard.estimate.approvedAutomatically");
            } else {
                doneKey.set("orderCard.estimate.submitted");
            }
        }));
    }

    public void closeWithoutRepair() {
        endDiagnosis(() -> actOnDiagnosis(
                id -> closeWithoutRepair.handle(new CloseWithoutRepair(id)),
                loaded -> doneKey.set("orderCard.closed")));
    }

    /**
     * Records that the customer declined the estimate; the vehicle then waits to be handed back.
     *
     * @param expectedVersion the version of the card the user confirmed on
     */
    public void declineEstimate(long expectedVersion, String reason) {
        act(
                id -> declineEstimate.handle(new DeclineEstimate(id, expectedVersion, reason)),
                loaded -> doneKey.set("orderCard.closed"));
    }

    /**
     * Takes an estimate nobody approved, or an order closed without repair, back to the diagnosis.
     *
     * @param expectedVersion the version of the card the user confirmed on
     */
    public void returnToDiagnosis(long expectedVersion, String reason) {
        act(
                id -> returnToDiagnosis.handle(new ReturnToDiagnosis(id, expectedVersion, reason)),
                loaded -> doneKey.set("orderCard.returnedToDiagnosis"));
    }

    /**
     * Cancels the order and its open work items; the reason goes into the history.
     *
     * @param expectedVersion the version of the card the user confirmed on
     */
    public void cancel(long expectedVersion, String reason) {
        act(
                id -> cancel.handle(new CancelOrder(id, expectedVersion, reason)),
                loaded -> doneKey.set("orderCard.cancelled"));
    }

    /** Notes that the customer was told of the ready vehicle: after a call, or once the message is copied. */
    public void customerTold(ContactChannel channel) {
        act(
                id -> recordTold.handle(new RecordCustomerTold(id, channel)),
                loaded -> doneKey.set("orderCard.tell.done." + channel.name()));
    }

    /**
     * Moves the item as one rendering of the card showed it: the order, the item and the version all come from that
     * rendering, so a menu left open across a refresh never acts on a newer card. Ignored for another order.
     */
    public void changeItem(ShownItem shown, WorkItemAction action) {
        if (shown.orderId().equals(orderId)) {
            changeItem(shown.item(), action, shown.version());
        }
    }

    /**
     * Moves the item as the user saw it.
     *
     * @param expectedVersion the version of the card the user acted on; a cancellation needs it unchanged
     */
    public void changeItem(OrderCard.Item item, WorkItemAction action, long expectedVersion) {
        var missing = new AtomicReference<List<PartShortage>>(List.of());
        // The person may have left for another order by the time the warning comes.
        OrderNumber number = card.get().order().number();
        Runnable warn = () -> {
            if (!missing.get().isEmpty()) {
                shortage.set(null);
                shortage.set(new Shortage(number, missing.get()));
            }
        };
        act(
                id -> missing.set(changeWorkItem.handle(
                        new ChangeWorkItemStatus(id, item.id(), item.status(), action, expectedVersion))),
                loaded -> warn.run(),
                // Also when the item was finished and only reading the card again failed.
                warn);
    }

    /** Takes a finished item back into work, as {@link #changeItem(ShownItem, WorkItemAction)} moves it. */
    public void reopenItem(ShownItem shown, String reason) {
        if (shown.orderId().equals(orderId)) {
            act(
                    id -> reopenWorkItem.handle(
                            new ReopenWorkItem(id, shown.item().id(), shown.version(), reason)),
                    loaded -> doneKey.set("orderCard.item.reopened"));
        }
    }

    /**
     * Reads the order again after a dialog's save was refused because the order changed meanwhile; the dialog keeps
     * the input and shows the message itself.
     */
    public void changedMeanwhile(OrderId id) {
        if (id.equals(orderId)) {
            load();
        }
    }

    /** After the approval dialog recorded the customer's consent. */
    public void approved() {
        announce("orderCard.estimate.approved");
    }

    /** After the payment dialog handed the vehicle over. */
    public void handedOver() {
        announce("orderCard.handedOver");
    }

    /** After the payment dialog recorded a payment or a correction. */
    public void paymentRecorded() {
        announce("orderCard.payment.recorded");
    }

    /** After the due date dialog moved the date. */
    public void dueDateChanged() {
        announce("orderCard.dueDate.changed");
    }

    /** After the work item dialog added a job to the estimate. */
    public void itemAdded() {
        announce("orderCard.item.added");
    }

    /**
     * After the work item dialog proposed extra work: says whether it went to the customer or, below the no-call
     * threshold, was approved at once.
     */
    public void extraWorkProposed(WorkItemId itemId) {
        doneKey.set(null);
        load(loaded -> loaded.card().items().stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .ifPresent(item -> doneKey.set(
                        approvedAutomatically(item)
                                ? "orderCard.extraWork.approvedAutomatically"
                                : "orderCard.extraWork.sent")));
    }

    /** After the approval dialog recorded the customer's consent to extra work. */
    public void extraWorkApproved() {
        announce("orderCard.extraWork.approved");
    }

    /** After the decline dialog recorded that the customer refused extra work. */
    public void extraWorkDeclined() {
        announce("orderCard.extraWork.declined");
    }

    /** What the signed-in person may do with the item now, in the order of the work. */
    public List<WorkItemAction> itemActions(OrderCard.Item item) {
        return mayChangeItems.get() ? item.actions().stream().sorted().toList() : List.of();
    }

    /** How the row of the item offers what the signed-in person may do with it now; see {@link ItemControls}. */
    public ItemControls itemControls(OrderCard.Item item) {
        return ItemControls.of(itemActions(item), mayDecide(item));
    }

    /** The customer's names as stored, surname first, without the ones they did not give. */
    public static String customerName(BoardRow order) {
        return Stream.of(order.customerSurname(), order.customerName(), order.customerPatronymic())
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(" "));
    }

    /**
     * Whether the person may approve or decline the item for the customer now: only proposed extra work, while the
     * order is in repair.
     */
    public boolean mayDecide(OrderCard.Item item) {
        return mayDecideExtraWork.get() && item.status() == WorkItemStatus.PROPOSED;
    }

    /** Whether the estimate was approved without asking the customer, as it was below the threshold. */
    public static boolean approvedAutomatically(OrderCard card) {
        return card.approval() != null && card.approval().channel() == ApprovalChannel.AUTOMATIC;
    }

    /**
     * Whether the extra work was approved without asking the customer, as it was below the threshold: by the stored
     * approval, whatever the item went through since.
     */
    public static boolean approvedAutomatically(OrderCard.Item item) {
        return item.approval() != null && item.approval().channel() == ApprovalChannel.AUTOMATIC;
    }

    /** Whether the item was proposed as extra work during the repair, rather than estimated in the diagnosis. */
    public static boolean isExtraWork(OrderCard.Item item) {
        return !item.history().isEmpty() && item.history().getFirst().to() == WorkItemStatus.PROPOSED;
    }

    /** The jobs of the estimate the customer was asked about, without the extra work proposed later. */
    public static List<OrderCard.Item> estimateItems(OrderCard card) {
        return card.items().stream().filter(item -> !isExtraWork(item)).toList();
    }

    static List<OrderCard.Item> activeItems(OrderCard card) {
        return card.items().stream()
                .filter(item -> ACTIVE.contains(item.status()))
                .toList();
    }

    /** Where the payments of the order stand: what is due, or that it is paid, or how much was paid beyond it. */
    public static BalanceLine balanceLine(BoardRow order) {
        Balance balance = order.balance();
        if (!balance.overpaid().equals(Money.ZERO)) {
            // Until the work is done its cost still grows, so money ahead of it is a deposit.
            boolean done = DONE.contains(order.status());
            return new BalanceLine(
                    done ? "orderCard.balance.overpaid" : "orderCard.balance.prepaid", balance.overpaid());
        }
        return balance.isOwed() || balance.paid().equals(Money.ZERO)
                ? new BalanceLine("orderCard.balance.due", balance.due())
                : new BalanceLine("orderCard.balance.paid", balance.paid());
    }

    /** @param key the message key that names the amount */
    public record BalanceLine(String key, Money amount) {}

    /**
     * The amounts of the card. The main one is what the work costs now, the same as in the orders table; what the
     * customer approved stands beside it once cancelled or extra work makes the two differ.
     */
    public static Amounts amounts(OrderCard card) {
        Money total = card.order().estimateTotal();
        Money approved = card.approval() == null ? null : card.approval().total();
        Money estimate = estimateItems(card).stream()
                .filter(item -> ACTIVE.contains(item.status()))
                .map(OrderCard.Item::total)
                .reduce(Money.ZERO, Money::plus);
        return new Amounts(total, total.equals(approved) ? null : approved, estimate);
    }

    /**
     * @param total the work not cancelled, with the approved extra work
     * @param approved the estimate as the customer approved it, {@code null} before that and when it equals the total
     * @param estimate the jobs of the estimate not cancelled, without extra work
     */
    public record Amounts(Money total, Money approved, Money estimate) {}

    public OrderId orderId() {
        return orderId;
    }

    /** The order as last read, {@code null} before the first read. */
    public ReadOnlyObjectProperty<OrderCard> cardProperty() {
        return card.getReadOnlyProperty();
    }

    /** The actions of the header the signed-in person may take now. */
    public ObservableList<OrderAction> actions() {
        return actions;
    }

    /** The status changes of the order and its items, newest first. */
    public ObservableList<HistoryLine> history() {
        return history;
    }

    /** Whether the person may record the diagnosis now. */
    public ReadOnlyBooleanProperty mayDiagnoseProperty() {
        return mayDiagnose.getReadOnlyProperty();
    }

    /** Whether the person could submit the estimate if nothing were missing; {@link NextStep} says what is. */
    public ReadOnlyBooleanProperty estimateBlockedProperty() {
        return estimateBlocked.getReadOnlyProperty();
    }

    /** True while the diagnosis is being stored or ended; its fields wait. */
    public ReadOnlyBooleanProperty diagnosisBusyProperty() {
        return diagnosisBusy.getReadOnlyProperty();
    }

    /** Whether the work is done, so that its receipt can be printed. */
    public ReadOnlyBooleanProperty hasWorkReceiptProperty() {
        return hasWorkReceipt.getReadOnlyProperty();
    }

    /** Whether the person may record payments, which an order takes in every status. */
    public ReadOnlyBooleanProperty mayTakePaymentProperty() {
        return mayTakePayment.getReadOnlyProperty();
    }

    /** Whether the vehicle waits to be collected and the person may note that the customer was told. */
    public ReadOnlyBooleanProperty mayTellCustomerProperty() {
        return mayTellCustomer.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty mayChangeDueDateProperty() {
        return mayChangeDueDate.getReadOnlyProperty();
    }

    /**
     * What the add-item button adds now: a job of the estimate during the diagnosis, extra work during the repair;
     * {@code null} when the person may add nothing.
     */
    public ReadOnlyObjectProperty<WorkItemDialogViewModel.Mode> itemModeProperty() {
        return itemMode.getReadOnlyProperty();
    }

    /** The message key of the work item dialog's title. */
    public static String itemDialogTitleKey(WorkItemDialogViewModel.Mode mode) {
        return mode == WorkItemDialogViewModel.Mode.EXTRA_WORK
                ? "workItemDialog.extraWork.title"
                : "workItemDialog.title";
    }

    /** How many extra work items await the customer's decision. */
    public ReadOnlyIntegerProperty pendingProposalsProperty() {
        return pendingProposals.getReadOnlyProperty();
    }

    /** The findings as typed, filled from the stored diagnosis whenever that changes. */
    public StringProperty findingsProperty() {
        return findings;
    }

    /** The message key of what is wrong with the findings or the fee as typed, shown under the field. */
    public StringProperty diagnosisErrorKeyProperty() {
        return diagnosisErrorKey;
    }

    /** The diagnosis fee as typed. */
    public StringProperty feeProperty() {
        return fee;
    }

    /** The message key of the last problem, set again for each one. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }

    /** The parts the work finished last used beyond the stock, set again each time; the work is finished all the same. */
    public ReadOnlyObjectProperty<Shortage> shortageProperty() {
        return shortage.getReadOnlyProperty();
    }

    /** The spares a finished work item of this order used beyond the stock. */
    public record Shortage(OrderNumber order, List<PartShortage> parts) {}

    private void announce(String key) {
        doneKey.set(null);
        doneKey.set(key);
        load();
    }

    private void load() {
        load(loaded -> {});
    }

    private void load(Consumer<Loaded> onDone) {
        int load = ++latestLoad;
        OrderId id = orderId;
        background.run(
                () -> read(id),
                loaded -> {
                    if (load == latestLoad) {
                        show(loaded);
                    }
                    onDone.accept(loaded);
                },
                refused -> fail(refused.messageKey()));
    }

    // The card comes back with the action, so its status is known when the success is announced.
    private void act(Consumer<OrderId> work, Consumer<Loaded> onDone) {
        act(work, onDone, () -> {});
    }

    /** @param onNotDone runs after a refusal and after any other failure */
    private void act(Consumer<OrderId> work, Consumer<Loaded> onDone, Runnable onNotDone) {
        int load = ++latestLoad;
        OrderId id = orderId;
        doneKey.set(null);
        background.run(
                () -> {
                    work.accept(id);
                    return read(id);
                },
                loaded -> {
                    if (load == latestLoad) {
                        show(loaded);
                    }
                    onDone.accept(loaded);
                },
                refused -> {
                    onNotDone.run();
                    actionRefused(id, refused.messageKey());
                },
                onNotDone);
    }

    private void actionRefused(OrderId id, String key) {
        if (!id.equals(orderId)) {
            return;
        }
        if ("order.diagnosis.tooLong".equals(key) || DIAGNOSIS_CHANGED.equals(key)) {
            // Shown at the field like the other checks of the typing; reading the order again could replace it.
            keepTyped(key);
            return;
        }
        fail(key);
        load();
    }

    // A refresh may have replaced the fields while the report was being stored.
    private void keepTyped(String key) {
        findings.set(storing.findings());
        fee.set(storing.fee());
        shownDiagnosis = storing.shown();
        shownDiagnosisVersion = storing.seen();
        diagnosisErrorKey.set(key);
    }

    private Loaded read(OrderId id) {
        Actor by = actor.current();
        OrderCard read = openOrder.handle(new OpenOrder(id));
        Set<Permission> granted = EnumSet.noneOf(Permission.class);
        ASKED.stream().filter(permission -> access.allows(by, permission)).forEach(granted::add);
        return new Loaded(read, granted);
    }

    private void show(Loaded loaded) {
        OrderCard read = loaded.card();
        Set<Permission> granted = loaded.granted();
        OrderStatus status = read.order().status();
        mayDiagnose.set(status == OrderStatus.DIAGNOSIS && granted.contains(Permission.ORDER_DIAGNOSE));
        mayChangeDueDate.set(granted.contains(Permission.ORDER_ACCEPT)
                && status != OrderStatus.HANDED_OVER
                && status != OrderStatus.CANCELLED);
        mayChangeItems.set(granted.contains(Permission.WORK_ITEM_CHANGE));
        mayTellCustomer.set(status == OrderStatus.READY && granted.contains(Permission.ORDER_HAND_OVER));
        hasWorkReceipt.set(WorkReceipt.availableFor(status));
        mayTakePayment.set(granted.contains(Permission.ORDER_TAKE_PAYMENT));
        if (!granted.contains(Permission.ORDER_DIAGNOSE)) {
            itemMode.set(null);
        } else if (status == OrderStatus.DIAGNOSIS) {
            itemMode.set(WorkItemDialogViewModel.Mode.ESTIMATE);
        } else if (IN_REPAIR.contains(status)) {
            itemMode.set(WorkItemDialogViewModel.Mode.EXTRA_WORK);
        } else {
            itemMode.set(null);
        }
        mayDecideExtraWork.set(IN_REPAIR.contains(status) && granted.contains(Permission.ORDER_APPROVE_ESTIMATE));
        pendingProposals.set(read.order().pendingProposals());
        estimateBlocked.set(mayDiagnose.get() && !read.missingForEstimate().isEmpty());
        actions.setAll(read.actions().stream()
                .filter(action -> NEEDS.containsKey(action) && granted.contains(NEEDS.get(action)))
                .sorted()
                .toList());
        history.setAll(HistoryLine.of(read));
        showDiagnosis(read);
        card.set(read);
    }

    /**
     * Typing is kept, also when somebody else recorded a report meanwhile: then the person is told, and the report is
     * refused as it was typed without seeing the other one. Once the person cannot store it any more, it would only
     * look stored.
     */
    private void showDiagnosis(OrderCard read) {
        boolean changed = !Objects.equals(read.diagnosis(), shownDiagnosis);
        if (!mayDiagnose.get() || (changed && (openedAnew || !diagnosisUnsaved()))) {
            takeDiagnosis(read);
        } else if (changed && !diagnosisBusy.get()) {
            // While a report is being stored the change may be that report; the answer to it tells.
            diagnosisErrorKey.set(DIAGNOSIS_CHANGED);
        }
        openedAnew = false;
    }

    private void fail(String key) {
        errorKey.set(null);
        errorKey.set(key);
    }

    /**
     * The findings and the fee as typed.
     *
     * @param shown the stored report the typing started from, {@code null} if there was none
     * @param seen the {@link OrderCard#diagnosisVersion()} of that report
     */
    private record Draft(String findings, String fee, OrderCard.Diagnosis shown, int seen) {}

    private record Loaded(OrderCard card, Set<Permission> granted) {}

    /**
     * One work item as a rendering of the card showed it, with the order and its version from the same card.
     *
     * @param version the {@link BoardRow#version()} of that card
     */
    public record ShownItem(OrderId orderId, long version, OrderCard.Item item) {

        /** The item as shown on {@code card}. */
        public static ShownItem on(OrderCard card, OrderCard.Item item) {
            return new ShownItem(card.order().id(), card.order().version(), item);
        }
    }

    /**
     * The controls of one row of the items table: at most one in sight, the rest in a menu, so that the row stays
     * narrow in every language.
     *
     * @param decision whether the control in sight is the customer's decision on proposed extra work
     * @param primary the step forward in sight, {@code null} when there is none or the decision takes its place
     * @param more the other actions, for the menu: waiting for parts before cancelling, cancelling last
     */
    public record ItemControls(boolean decision, WorkItemAction primary, List<WorkItemAction> more) {

        /** The steps forward in the order they are preferred in sight. */
        private static final List<WorkItemAction> FORWARD =
                List.of(WorkItemAction.START, WorkItemAction.PARTS_ARRIVED, WorkItemAction.FINISH);

        public ItemControls {
            more = List.copyOf(more);
        }

        /** Splits the available actions; with a decision to record, every action goes to the menu. */
        public static ItemControls of(Collection<WorkItemAction> available, boolean decision) {
            WorkItemAction primary = decision
                    ? null
                    : FORWARD.stream().filter(available::contains).findFirst().orElse(null);
            List<WorkItemAction> more = available.stream()
                    .filter(action -> action != primary)
                    .distinct()
                    .sorted(Comparator.comparing((WorkItemAction action) -> action == WorkItemAction.CANCEL)
                            .thenComparing(Comparator.naturalOrder()))
                    .toList();
            return new ItemControls(decision, primary, more);
        }
    }
}
