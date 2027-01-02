package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainEvent;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Repair order aggregate (tw-docs/adr/0005): diagnosis, work items, estimate approval, status history and activity log.
 *
 * <p>Every status change goes through {@link OrderTransitions}, and the machine is fired before any data changes, so a
 * rejected action leaves the order untouched. The status is always the last entry of the history. The order follows
 * its work items by itself: it waits for parts while every open item waits, it is ready once all active work is
 * done and every proposal has been resolved, and it is in progress again once a finished item is reopened.
 *
 * <p>The planned due date is a calendar day in the workshop's zone, which the domain does not know: callers pass
 * {@code today} as the workshop sees it.
 */
public final class RepairOrder {

    private static final Set<OrderStatus> IN_WORK = EnumSet.of(OrderStatus.IN_PROGRESS, OrderStatus.WAITING_FOR_PARTS);
    private static final Set<OrderStatus> ITEMS_CANCELLABLE = EnumSet.of(
            OrderStatus.DIAGNOSIS, OrderStatus.APPROVAL, OrderStatus.IN_PROGRESS, OrderStatus.WAITING_FOR_PARTS);
    private static final Set<OrderStatus> FINAL = EnumSet.of(OrderStatus.HANDED_OVER, OrderStatus.CANCELLED);
    /** The work is done in these, so a due date in the past no longer makes the order late. */
    private static final Set<OrderStatus> NEVER_OVERDUE =
            EnumSet.of(OrderStatus.READY, OrderStatus.HANDED_OVER, OrderStatus.CANCELLED);

    private final OrderId id;
    private final OrderNumber number;
    private final CustomerId customerId;
    private final SubjectId subjectId;
    private final String complaint;
    private final IntakeNotes intake;
    private final List<WorkItem> items;
    private final List<StatusChange<OrderStatus>> history;
    private final List<OrderActivity> activities;
    private final List<Payment> payments;
    private final long version;
    private final List<DomainEvent> pendingEvents = new ArrayList<>();
    private DiagnosticReport diagnosis;
    private Approval approval;
    private LocalDate dueDate;

    private RepairOrder(
            OrderId id,
            OrderNumber number,
            CustomerId customerId,
            SubjectId subjectId,
            String complaint,
            IntakeNotes intake,
            LocalDate dueDate,
            DiagnosticReport diagnosis,
            Approval approval,
            List<WorkItem> items,
            List<StatusChange<OrderStatus>> history,
            List<OrderActivity> activities,
            List<Payment> payments,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.number = Objects.requireNonNull(number, "number");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
        if (complaint == null) {
            throw new DomainException("order.complaint.missing");
        }
        this.complaint = complaint;
        this.intake = Objects.requireNonNull(intake, "intake");
        this.dueDate = requireDueDate(dueDate);
        this.diagnosis = diagnosis;
        this.approval = approval;
        this.items = items;
        this.history = history;
        this.activities = activities;
        this.payments = payments;
        this.version = version;
    }

    /**
     * A new order at intake.
     *
     * @param complaint what the customer reports, possibly empty
     * @param intake the condition of the vehicle and what was left with it
     * @param dueDate the day the vehicle is promised back, not before {@code today}
     * @param today the workshop's calendar day at {@code at}
     */
    public static RepairOrder accept(
            OrderNumber number,
            CustomerId customerId,
            SubjectId subjectId,
            String complaint,
            IntakeNotes intake,
            LocalDate dueDate,
            LocalDate today,
            UserId by,
            Instant at) {
        requireNotPast(dueDate, today, at);
        List<StatusChange<OrderStatus>> history = new ArrayList<>();
        history.add(StatusChange.initial(OrderStatus.ACCEPTED, by, at));
        var order = new RepairOrder(
                OrderId.newId(),
                number,
                customerId,
                subjectId,
                OrderTexts.complaint(complaint),
                intake,
                dueDate,
                null,
                null,
                new ArrayList<>(),
                history,
                new ArrayList<>(),
                new ArrayList<>(),
                0);
        order.pendingEvents.add(new OrderAccepted(order.id, number, customerId, subjectId, dueDate, at));
        return order;
    }

    /**
     * Rebuilds an order from storage; raises no events. Rejects data the order could not have reached through its
     * transitions, so a damaged row fails on loading instead of leaving an order that no action can move.
     */
    public static RepairOrder restore(Snapshot snapshot) {
        List<WorkItem> items =
                snapshot.items().stream().map(WorkItem::restore).collect(Collectors.toCollection(ArrayList::new));
        var order = new RepairOrder(
                snapshot.id(),
                snapshot.number(),
                snapshot.customerId(),
                snapshot.subjectId(),
                snapshot.complaint(),
                snapshot.intake(),
                snapshot.dueDate(),
                snapshot.diagnosis(),
                snapshot.approval(),
                items,
                new ArrayList<>(StatusChange.requireChain(
                        snapshot.history(), OrderStatus.ACCEPTED, OrderTransitions.MACHINE::leadsTo)),
                new ArrayList<>(snapshot.activities()),
                new ArrayList<>(snapshot.payments()),
                snapshot.version());
        order.requireConsistent();
        return order;
    }

    /** Plain data for the persistence adapter. */
    public Snapshot snapshot() {
        return new Snapshot(
                id,
                number,
                customerId,
                subjectId,
                complaint,
                intake,
                dueDate,
                diagnosis,
                approval,
                items.stream().map(WorkItem::snapshot).toList(),
                history,
                activities,
                payments,
                version);
    }

    /** The mechanic takes the vehicle for diagnosis. */
    public void startDiagnosis(UserId by, Instant at) {
        transition(OrderAction.START_DIAGNOSIS, by, at, null);
    }

    /**
     * Records or replaces the diagnosis; possible only during diagnosis. The activity log keeps the replaced one, and
     * the same findings and fee again change nothing.
     *
     * @param seen the {@link #diagnosisVersion()} the mechanic saw while typing; a report recorded since is not
     *     replaced
     */
    public void recordDiagnosis(int seen, String findings, Money fee, UserId by, Instant at) {
        requireStatus(OrderStatus.DIAGNOSIS, "order.diagnosis.locked");
        var recorded = new DiagnosticReport(findings, fee, by, at);
        if (diagnosis != null
                && diagnosis.findings().equals(findings)
                && diagnosis.fee().equals(fee)) {
            return;
        }
        // Only what is typed now: a longer report stored earlier may still get another fee.
        if (diagnosis == null || !diagnosis.findings().equals(findings)) {
            OrderTexts.checkFindings(findings);
        }
        if (seen != diagnosisVersion()) {
            throw new DomainException("order.diagnosis.changed");
        }
        requireChargesFit(fee, items.stream());
        if (diagnosis != null) {
            activities.add(new DiagnosisReplaced(diagnosis, by, at));
        }
        diagnosis = recorded;
        pendingEvents.add(new ChargesChanged(id, at));
    }

    /** Adds a job to the estimate during diagnosis. Prices are fixed on the item when it is added. */
    public WorkItem addWorkItem(long serviceTypeId, Money labour, List<PartLine> parts, UserId by, Instant at) {
        requireStatus(OrderStatus.DIAGNOSIS, "order.items.locked");
        var item = WorkItem.create(serviceTypeId, labour, parts, WorkItemStatus.CREATED, by, at);
        requireChargesFit(fee(), Stream.concat(items.stream(), Stream.of(item)));
        items.add(item);
        pendingEvents.add(new ChargesChanged(id, at));
        return item;
    }

    /** Proposes a job during repair and approves it immediately if its total is below the policy threshold. */
    public WorkItem proposeExtraWork(
            long serviceTypeId, Money labour, List<PartLine> parts, ApprovalPolicy policy, UserId by, Instant at) {
        requireExtraWorkInRepair();
        var item = WorkItem.create(serviceTypeId, labour, parts, WorkItemStatus.PROPOSED, by, at);
        requireChargesFit(fee(), Stream.concat(items.stream(), Stream.of(item)));
        Money total = item.total();
        var automatic = policy.autoApprove(total, by, at);
        items.add(item);
        automatic.ifPresentOrElse(
                granted -> approveExtraWork(item, granted),
                () -> pendingEvents.add(new ExtraWorkProposed(id, item.id(), total, at)));
        return item;
    }

    public void approveExtraWork(WorkItemId itemId, ApprovalChannel channel, String approvedBy, UserId by, Instant at) {
        WorkItem item = requireProposedItem(itemId);
        requireManualChannel(channel);
        OrderTexts.checkApprovedBy(approvedBy);
        approveExtraWork(item, new Approval(channel, approvedBy, item.total(), by, at));
    }

    public void declineExtraWork(WorkItemId itemId, String note, UserId by, Instant at) {
        WorkItem item = requireProposedItem(itemId);
        String given = OrderTexts.reason(note);
        applyToItem(item, WorkItemAction.DECLINE, by, at, given);
        reconcileWithItems(by, at);
    }

    /**
     * Sends the estimate to the customer. Below the {@code policy} threshold it is approved at once, and the history
     * shows both steps.
     */
    public void submitEstimate(ApprovalPolicy policy, UserId by, Instant at) {
        Objects.requireNonNull(policy, "policy");
        transition(OrderAction.SUBMIT_ESTIMATE, by, at, null);
        Money total = estimateTotal();
        policy.autoApprove(total, by, at)
                .ifPresentOrElse(
                        automatic -> approve(automatic, by, at),
                        () -> pendingEvents.add(new EstimateReady(id, total, at)));
    }

    /**
     * Records the customer's approval of the current estimate. The approval fixes the total, so it needs the order
     * unchanged since the user saw it: an item cancelled meanwhile would make the customer approve another amount.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     * @param approvedBy who approved for the customer
     */
    public void approveEstimate(
            long expectedVersion, ApprovalChannel channel, String approvedBy, UserId by, Instant at) {
        requireVersion(expectedVersion);
        requireManualChannel(channel);
        OrderTexts.checkApprovedBy(approvedBy);
        approve(new Approval(channel, approvedBy, estimateTotal(), by, at), by, at);
    }

    /**
     * The customer declined the whole estimate: its items are cancelled, and the vehicle is ready to be handed back
     * with only the diagnosis charged. The cancelled items do not come back, so it needs the order unchanged since the
     * user saw it.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     * @param reason why the customer declined, for the history
     */
    public void declineEstimate(long expectedVersion, String reason, UserId by, Instant at) {
        requireVersion(expectedVersion);
        String given = OrderTexts.requiredReason(reason, "order.decline.reason");
        transition(OrderAction.DECLINE_ESTIMATE, by, at, given);
        cancelUnfinishedItems(given, by, at);
    }

    /** Ends the diagnosis without repair: the vehicle is ready to be handed back with only the diagnosis charged. */
    public void closeWithoutRepair(UserId by, Instant at) {
        transition(OrderAction.CLOSE_WITHOUT_REPAIR, by, at, null);
    }

    /**
     * Takes an estimate the customer has not approved back to the diagnosis, where it can be corrected, or an order
     * that was closed without repair: the customer changed their mind, or it was closed by mistake. The items stay as
     * they are, cancelled ones included.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     * @param reason why, for the history
     */
    public void returnToDiagnosis(long expectedVersion, String reason, UserId by, Instant at) {
        requireVersion(expectedVersion);
        String given = OrderTexts.requiredReason(reason, "order.return.reason");
        transition(OrderAction.RETURN_TO_DIAGNOSIS, by, at, given);
    }

    /**
     * Takes a finished work item back into work until the vehicle is handed over; a ready order is in progress again.
     * Its price, its approval and the payments stay.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}: the item may have
     *     been reopened and finished again meanwhile
     * @param reason why, for the history
     */
    public void reopenWorkItem(WorkItemId itemId, long expectedVersion, String reason, UserId by, Instant at) {
        requireVersion(expectedVersion);
        WorkItem item = item(itemId);
        String given = OrderTexts.requiredReason(reason, "order.reopen.reason");
        if (!orderAllows(WorkItemAction.REOPEN)) {
            throw new DomainException("order.items.locked", status());
        }
        if (!item.isDone()) {
            throw new DomainException("order.workItem.stale");
        }
        applyToItem(item, WorkItemAction.REOPEN, by, at, given);
        reconcileWithItems(by, at);
    }

    /**
     * Moves one work item and lets the order follow. Work actions need an order in work; cancelling an item is also
     * possible during diagnosis and approval, which is how the customer approves only part of the estimate.
     *
     * <p>Both expectations come from what the user saw. Every action needs the item still in {@code expectedStatus};
     * a cancellation cannot be undone, so it also needs the whole order unchanged since then: the estimate may have
     * been approved meanwhile with the item still created.
     *
     * @param expectedStatus the item's status the user saw, else {@code order.workItem.stale}
     * @param expectedVersion the order's {@link #version()} the user saw; checked only for
     *     {@link WorkItemAction#CANCEL}, else {@code order.stale}
     */
    public void changeWorkItem(
            WorkItemId itemId,
            WorkItemStatus expectedStatus,
            WorkItemAction action,
            long expectedVersion,
            UserId by,
            Instant at) {
        if (action == WorkItemAction.CANCEL) {
            requireVersion(expectedVersion);
        }
        WorkItem item = item(itemId);
        if (item.status() != expectedStatus) {
            throw new DomainException("order.workItem.stale");
        }
        if (isCustomerDecision(action)) {
            throw new DomainException("order.extraWork.useDecision");
        }
        if (action == WorkItemAction.REOPEN) {
            throw new DomainException("order.reopen.reason");
        }
        if (!orderAllows(action)) {
            throw new DomainException(
                    action == WorkItemAction.CANCEL ? "order.items.locked" : "order.items.notInWork", status());
        }
        applyToItem(item, action, by, at, null);
        reconcileWithItems(by, at);
    }

    /**
     * Cancels the order and every item that is not done yet. A cancellation cannot be undone, so it needs the order
     * unchanged since the user saw it: its status alone may stay the same while extra work is approved.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     */
    public void cancel(long expectedVersion, String reason, UserId by, Instant at) {
        requireVersion(expectedVersion);
        String given = OrderTexts.requiredReason(reason, "order.cancel.reason");
        transition(OrderAction.CANCEL, by, at, given);
        cancelUnfinishedItems(given, by, at);
    }

    /**
     * Adds an entry to the payments, whatever the status: a deposit comes before the work, and a debt may be paid or
     * money returned after the handover or a cancellation. An entry cannot be changed later, so it needs the order
     * unchanged since the user saw the balance; that also keeps one payment from being entered twice.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     */
    public void recordPayment(long expectedVersion, Payment payment) {
        requireVersion(expectedVersion);
        addPayment(payment);
    }

    /**
     * The vehicle goes back to the customer. A debt does not stop it, but it needs a reason, which the history keeps.
     * It cannot be undone, so it needs the order unchanged since the user saw the balance.
     *
     * @param expectedVersion the order's {@link #version()} the user saw, else {@code order.stale}
     * @param payment what the customer pays now, {@code null} if nothing
     * @param debtReason why the vehicle goes without full payment; ignored if nothing is owed
     */
    public void handOver(long expectedVersion, Payment payment, String debtReason, UserId by, Instant at) {
        requireVersion(expectedVersion);
        if (payment != null && payment.kind() != PaymentKind.PAYMENT) {
            throw new IllegalArgumentException("A handover takes a payment, not a " + payment.kind());
        }
        OrderTransitions.MACHINE.fire(this, status(), OrderAction.HAND_OVER);
        boolean owed = (payment == null ? balance() : balanceAfter(payment)).isOwed();
        String given = owed ? OrderTexts.requiredReason(debtReason, "order.handOver.debtReason") : null;
        if (payment != null) {
            addPayment(payment);
        }
        transition(OrderAction.HAND_OVER, by, at, given);
    }

    /**
     * Notes in the activity log that the customer was told the vehicle is ready; it may be told more than once. Raises
     * {@link CustomerInformed} for listeners.
     *
     * @throws DomainException {@code order.contact.notReady} unless the order is ready
     */
    public void recordCustomerTold(ContactChannel channel, UserId by, Instant at) {
        if (status() != OrderStatus.READY) {
            throw new DomainException("order.contact.notReady", status());
        }
        activities.add(new CustomerTold(channel, by, at));
        pendingEvents.add(new CustomerInformed(id, by, at));
    }

    /**
     * Moves the day the vehicle is promised back while the order is still open. Logs the move and raises
     * {@link DueDateChanged} for listeners. The same date changes nothing.
     *
     * @param expectedDueDate the due date the user saw; if someone moved it meanwhile, the move is refused with
     *     {@code order.dueDate.changed} rather than overwriting theirs
     * @param today the workshop's calendar day at {@code at}
     */
    public void changeDueDate(LocalDate expectedDueDate, LocalDate newDueDate, LocalDate today, UserId by, Instant at) {
        if (FINAL.contains(status())) {
            throw new DomainException("order.dueDate.locked", status());
        }
        if (!dueDate.equals(expectedDueDate)) {
            throw new DomainException("order.dueDate.changed");
        }
        requireNotPast(newDueDate, today, at);
        if (newDueDate.equals(dueDate)) {
            return;
        }
        LocalDate previous = dueDate;
        activities.add(new DueDateMoved(previous, newDueDate, by, at));
        dueDate = newDueDate;
        pendingEvents.add(new DueDateChanged(id, previous, newDueDate, by, at));
    }

    /**
     * Whether the vehicle should have been ready before {@code today}: the due date has passed and the work is not
     * done. A ready, handed over or cancelled order is never overdue.
     *
     * @param today the workshop's calendar day
     */
    public boolean isOverdue(LocalDate today) {
        return !NEVER_OVERDUE.contains(status()) && dueDate.isBefore(today);
    }

    public OrderId id() {
        return id;
    }

    public OrderNumber number() {
        return number;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public SubjectId subjectId() {
        return subjectId;
    }

    public String complaint() {
        return complaint;
    }

    /** What was noted about the vehicle at the intake. */
    public IntakeNotes intake() {
        return intake;
    }

    /** The day the vehicle is promised back, in the workshop's calendar. */
    public LocalDate dueDate() {
        return dueDate;
    }

    /** The optimistic locking version of the stored order; the domain never changes it. */
    public long version() {
        return version;
    }

    /** The {@code to} of the last history entry. */
    public OrderStatus status() {
        return history.getLast().to();
    }

    public List<StatusChange<OrderStatus>> history() {
        return List.copyOf(history);
    }

    public List<OrderActivity> activities() {
        return List.copyOf(activities);
    }

    public List<WorkItem> items() {
        return List.copyOf(items);
    }

    /** The work item with this id; an unknown id is a {@link DomainException}. */
    public WorkItem item(WorkItemId itemId) {
        return items.stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new DomainException("order.item.notFound", itemId));
    }

    public Optional<DiagnosticReport> diagnosis() {
        return Optional.ofNullable(diagnosis);
    }

    /** How many diagnoses were recorded so far, the replaced ones included; zero before the first. */
    public int diagnosisVersion() {
        long replaced =
                activities.stream().filter(DiagnosisReplaced.class::isInstance).count();
        return (int) replaced + (diagnosis == null ? 0 : 1);
    }

    public Optional<Approval> approval() {
        return Optional.ofNullable(approval);
    }

    /** The sum of active items, excluding the diagnosis fee. */
    public Money estimateTotal() {
        return activeItems().map(WorkItem::total).reduce(Money.ZERO, Money::plus);
    }

    public List<Payment> payments() {
        return List.copyOf(payments);
    }

    /** The active work and the diagnosis fee against the payments. */
    public Balance balance() {
        return new Balance(estimateTotal().plus(fee()), paid(payments));
    }

    private Money fee() {
        return diagnosis == null ? Money.ZERO : diagnosis.fee();
    }

    /** Checked before a charge is added: an order whose sum does not fit could not be read back. */
    private static void requireChargesFit(Money fee, Stream<WorkItem> works) {
        requireFits(() -> works.filter(item -> item.isActive() || item.status() == WorkItemStatus.PROPOSED)
                .map(WorkItem::total)
                .reduce(fee, Money::plus));
    }

    private static Money requireFits(Supplier<Money> sum) {
        try {
            return sum.get().withinLimit();
        } catch (ArithmeticException tooLarge) {
            throw new DomainException("money.tooLarge");
        }
    }

    /** The actions a user may take now; drives the enabled buttons. */
    public Set<OrderAction> availableActions() {
        return OrderTransitions.MACHINE.available(this, status()).stream()
                .filter(OrderAction::isManual)
                .collect(Collectors.collectingAndThen(
                        Collectors.toCollection(() -> EnumSet.noneOf(OrderAction.class)),
                        Collections::unmodifiableSet));
    }

    /** The actions a user may take on one work item now. */
    public Set<WorkItemAction> availableActions(WorkItemId itemId) {
        return item(itemId).availableActions().stream()
                .filter(action -> !isCustomerDecision(action))
                .filter(this::orderAllows)
                .collect(Collectors.collectingAndThen(
                        Collectors.toCollection(() -> EnumSet.noneOf(WorkItemAction.class)),
                        Collections::unmodifiableSet));
    }

    /** Returns the events raised since the last call and forgets them; the use case publishes them after saving. */
    public List<DomainEvent> pullEvents() {
        List<DomainEvent> events = List.copyOf(pendingEvents);
        pendingEvents.clear();
        return events;
    }

    boolean hasDiagnosis() {
        return diagnosis != null;
    }

    boolean hasActiveItems() {
        return activeItems().findAny().isPresent();
    }

    boolean workComplete() {
        return items.stream().allMatch(item -> !item.isOpen() && item.status() != WorkItemStatus.PROPOSED);
    }

    /** True when there is at least one open item and every open item waits for parts. */
    boolean allOpenItemsWaiting() {
        List<WorkItem> open = items.stream().filter(WorkItem::isOpen).toList();
        return !open.isEmpty() && open.stream().allMatch(item -> item.status() == WorkItemStatus.WAITING_FOR_PARTS);
    }

    /**
     * The rules {@link #restore} adds to the history check: data that only the transitions may change must match the
     * history, and the order must already follow its items as {@link #reconcileWithItems} would make it.
     */
    private void requireConsistent() {
        OrderStatus current = status();
        if (items.stream().map(WorkItem::id).distinct().count() != items.size()) {
            throw inconsistent("duplicate item ids");
        }
        if (!reached(OrderStatus.DIAGNOSIS) && (diagnosis != null || !items.isEmpty())) {
            throw inconsistent("diagnosis or items before the diagnosis");
        }
        boolean diagnosed = history.stream()
                .anyMatch(change -> change.from() == OrderStatus.DIAGNOSIS && change.to() != OrderStatus.CANCELLED);
        if (diagnosed && diagnosis == null) {
            throw inconsistent("no diagnosis after the diagnosis");
        }
        boolean repaired = false;
        for (StatusChange<OrderStatus> change : history) {
            repaired |= change.to() == OrderStatus.IN_PROGRESS;
            if (repaired && change.to() == OrderStatus.DIAGNOSIS) {
                throw inconsistent("back in the diagnosis after the repair");
            }
        }
        boolean approved = history.stream()
                .anyMatch(change -> change.from() == OrderStatus.APPROVAL && change.to() == OrderStatus.IN_PROGRESS);
        if (approved != (approval != null)) {
            throw inconsistent("approval does not match the history");
        }
        if (!itemsMatch(current)) {
            throw inconsistent("item statuses do not match the order status");
        }
        requireConsistentItems();
        // The workshop's zone is unknown here, and no zone has a calendar day earlier than the lowest offset has.
        // A moved date is checked against the day of its move: the PC clock may have been corrected since the intake.
        LocalDate promised = activities.stream()
                .filter(DueDateMoved.class::isInstance)
                .map(activity -> ((DueDateMoved) activity).from())
                .findFirst()
                .orElse(dueDate);
        if (promised.isBefore(earliestDay(history.getFirst().at()))) {
            throw inconsistent("due date before the intake day");
        }
        requireConsistentActivities();
        Money paid = Money.ZERO;
        for (Payment payment : payments) {
            if (payment.kind() == PaymentKind.CORRECTION && paid.isLessThan(payment.amount())) {
                throw inconsistent("more money taken back than paid");
            }
            paid = plus(paid, payment);
        }
    }

    private void requireConsistentActivities() {
        LocalDate lastMovedTo = null;
        for (OrderActivity activity : activities) {
            if (activity instanceof DueDateMoved move) {
                if (lastMovedTo != null && !lastMovedTo.equals(move.from())) {
                    throw inconsistent("due date moves do not form a chain");
                }
                if (move.to().isBefore(earliestDay(move.at()))) {
                    throw inconsistent("due date moved into the past");
                }
                lastMovedTo = move.to();
            }
            if (activity instanceof DiagnosisReplaced && diagnosis == null) {
                throw inconsistent("an earlier diagnosis without a current one");
            }
            if (activity instanceof CustomerTold
                    && history.stream().noneMatch(change -> change.to() == OrderStatus.READY)) {
                throw inconsistent("the customer told about an order that was never ready");
            }
        }
        if (lastMovedTo != null && !lastMovedTo.equals(dueDate)) {
            throw inconsistent("last due date move does not match the due date");
        }
    }

    private static LocalDate earliestDay(Instant at) {
        return LocalDate.ofInstant(at, ZoneOffset.MIN);
    }

    private boolean itemsMatch(OrderStatus current) {
        return switch (current) {
            case DIAGNOSIS, APPROVAL ->
                items.stream().allMatch(item -> item.status() == WorkItemStatus.CREATED || !item.isActive());
            case IN_PROGRESS -> !workComplete() && !allOpenItemsWaiting();
            case WAITING_FOR_PARTS -> allOpenItemsWaiting();
            case ACCEPTED, READY, HANDED_OVER, CANCELLED -> workComplete();
        };
    }

    private void requireConsistentItems() {
        boolean reachedRepair = reached(OrderStatus.IN_PROGRESS);
        for (WorkItem item : items) {
            var itemHistory = item.history();
            var initial = itemHistory.getFirst();
            if (initial.to() == WorkItemStatus.PROPOSED && !reachedRepair) {
                throw inconsistent("extra work on an order that never entered repair");
            }

            var approvalStep = itemHistory.stream()
                    .filter(change -> change.from() == WorkItemStatus.PROPOSED && change.to() == WorkItemStatus.CREATED)
                    .findFirst();
            var granted = item.approval();
            if (approvalStep.isPresent() != granted.isPresent()) {
                throw inconsistent("extra work approval does not match the item history");
            }
            if (approvalStep.isPresent()) {
                var step = approvalStep.orElseThrow();
                var approval = granted.orElseThrow();
                if (!approval.total().equals(item.total())
                        || !approval.recordedBy().equals(step.by())
                        || !approval.at().equals(step.at())) {
                    throw inconsistent("extra work approval details do not match the item");
                }
                if (approval.channel() == ApprovalChannel.AUTOMATIC
                        && (!step.by().equals(initial.by()) || !step.at().equals(initial.at()))) {
                    throw inconsistent("automatic approval does not match the proposal actor and time");
                }
            }
        }
    }

    private boolean reached(OrderStatus status) {
        return history.stream().anyMatch(change -> change.to() == status);
    }

    private static LocalDate requireDueDate(LocalDate dueDate) {
        if (dueDate == null) {
            throw new DomainException("order.dueDate.missing");
        }
        return dueDate;
    }

    private static void requireNotPast(LocalDate dueDate, LocalDate today, Instant at) {
        Objects.requireNonNull(today, "today");
        // The second check is the one a stored order has to pass, should today and the time ever disagree.
        if (requireDueDate(dueDate).isBefore(today) || dueDate.isBefore(earliestDay(at))) {
            throw new DomainException("order.dueDate.past", dueDate, today);
        }
    }

    private DomainException inconsistent(String detail) {
        return new DomainException("order.restore.invalid", id, detail);
    }

    private Stream<WorkItem> activeItems() {
        return items.stream().filter(WorkItem::isActive);
    }

    private boolean orderAllows(WorkItemAction action) {
        return switch (action) {
            case CANCEL -> ITEMS_CANCELLABLE.contains(status());
            case REOPEN -> status() == OrderStatus.READY || IN_WORK.contains(status());
            case START, WAIT_FOR_PARTS, PARTS_ARRIVED, FINISH, APPROVE, DECLINE -> IN_WORK.contains(status());
        };
    }

    private static boolean isCustomerDecision(WorkItemAction action) {
        return action == WorkItemAction.APPROVE || action == WorkItemAction.DECLINE;
    }

    private void requireExtraWorkInRepair() {
        if (!IN_WORK.contains(status())) {
            throw new DomainException("order.extraWork.notInWork", status());
        }
    }

    private WorkItem requireProposedItem(WorkItemId itemId) {
        requireExtraWorkInRepair();
        WorkItem item = item(itemId);
        if (item.status() != WorkItemStatus.PROPOSED) {
            throw new DomainException("order.extraWork.notProposed", item.status());
        }
        return item;
    }

    private static void requireManualChannel(ApprovalChannel channel) {
        if (channel == ApprovalChannel.AUTOMATIC) {
            throw new DomainException("order.approval.channel", channel);
        }
    }

    private void approveExtraWork(WorkItem item, Approval granted) {
        // A proposal stored before there was a limit may not fit; it can still be declined.
        requireChargesFit(fee(), items.stream());
        recordItemChange(item, item.approve(granted));
        reconcileWithItems(granted.recordedBy(), granted.at());
    }

    private void requireVersion(long expectedVersion) {
        if (version != expectedVersion) {
            throw new DomainException("order.stale");
        }
    }

    private void requireStatus(OrderStatus required, String messageKey) {
        if (status() != required) {
            throw new DomainException(messageKey, status());
        }
    }

    private void approve(Approval granted, UserId by, Instant at) {
        transition(OrderAction.APPROVE_ESTIMATE, by, at, null);
        approval = granted;
        pendingEvents.add(new EstimateApproved(id, granted, at));
    }

    /**
     * Replaces the task cascades of the old workflow: the order status follows the latest status of its items.
     */
    private void reconcileWithItems(UserId by, Instant at) {
        OrderStatus current = status();
        if (current == OrderStatus.READY && !workComplete()) {
            transition(OrderAction.REOPEN, by, at, null);
            return;
        }
        if (!IN_WORK.contains(current)) {
            return;
        }
        if (workComplete()) {
            if (current == OrderStatus.WAITING_FOR_PARTS) {
                transition(OrderAction.PARTS_ARRIVED, by, at, null);
            }
            transition(OrderAction.FINISH, by, at, null);
        } else if (current == OrderStatus.IN_PROGRESS && allOpenItemsWaiting()) {
            transition(OrderAction.WAIT_FOR_PARTS, by, at, null);
        } else if (current == OrderStatus.WAITING_FOR_PARTS && !allOpenItemsWaiting()) {
            transition(OrderAction.PARTS_ARRIVED, by, at, null);
        }
    }

    private void addPayment(Payment payment) {
        balanceAfter(payment);
        payments.add(payment);
        pendingEvents.add(new PaymentRecorded(id, payment, payment.at()));
    }

    private Balance balanceAfter(Payment payment) {
        Balance now = balance();
        if (payment.kind() == PaymentKind.CORRECTION && now.paid().isLessThan(payment.amount())) {
            throw new DomainException("payment.correction.tooMuch");
        }
        // Money taken back only makes the sum smaller.
        Money paid = payment.kind() == PaymentKind.CORRECTION
                ? plus(now.paid(), payment)
                : requireFits(() -> plus(now.paid(), payment));
        return new Balance(now.charged(), paid);
    }

    private static Money paid(List<Payment> payments) {
        Money paid = Money.ZERO;
        for (Payment payment : payments) {
            paid = plus(paid, payment);
        }
        return paid;
    }

    private static Money plus(Money paid, Payment payment) {
        return payment.kind() == PaymentKind.PAYMENT
                ? paid.plus(payment.amount())
                : new Money(paid.minor() - payment.amount().minor());
    }

    private void cancelUnfinishedItems(String reason, UserId by, Instant at) {
        items.stream()
                .filter(item -> item.isOpen() || item.status() == WorkItemStatus.PROPOSED)
                .forEach(item -> applyToItem(item, WorkItemAction.CANCEL, by, at, reason));
    }

    private void applyToItem(WorkItem item, WorkItemAction action, UserId by, Instant at, String note) {
        recordItemChange(item, item.apply(action, by, at, note));
    }

    private void recordItemChange(WorkItem item, StatusChange<WorkItemStatus> change) {
        pendingEvents.add(
                new WorkItemStatusChanged(id, item.id(), change.from(), change.to(), change.by(), change.at()));
    }

    private void transition(OrderAction action, UserId by, Instant at, String note) {
        OrderStatus from = status();
        OrderStatus to = OrderTransitions.MACHINE.fire(this, from, action);
        history.add(new StatusChange<>(from, to, by, at, note));
        pendingEvents.add(new OrderStatusChanged(id, from, to, by, at));
    }

    /**
     * Plain data for the persistence adapter.
     *
     * @param dueDate the day the vehicle is promised back, in the workshop's calendar
     * @param diagnosis {@code null} until recorded
     * @param approval {@code null} until approved
     * @param version the optimistic locking version the adapter compares on save
     */
    public record Snapshot(
            OrderId id,
            OrderNumber number,
            CustomerId customerId,
            SubjectId subjectId,
            String complaint,
            IntakeNotes intake,
            LocalDate dueDate,
            DiagnosticReport diagnosis,
            Approval approval,
            List<WorkItem.Snapshot> items,
            List<StatusChange<OrderStatus>> history,
            List<OrderActivity> activities,
            List<Payment> payments,
            long version) {

        public Snapshot {
            items = List.copyOf(items);
            history = List.copyOf(history);
            activities = List.copyOf(activities);
            payments = List.copyOf(payments);
        }
    }
}
