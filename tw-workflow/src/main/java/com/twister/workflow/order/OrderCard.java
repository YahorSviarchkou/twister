package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Everything the order card shows about one order, flat and with names resolved.
 *
 * @param order the header, as the board shows the order
 * @param intake what was noted about the vehicle when it came in
 * @param diagnosis {@code null} until recorded
 * @param approval {@code null} until the estimate is approved
 * @param items all work items in the order they were added, cancelled and declined ones included
 * @param dueDateMoves the moves in the order they were made, oldest first
 * @param earlierDiagnoses the replaced versions of the diagnosis, oldest first
 * @param told when the customer was told that the vehicle is ready, oldest first
 * @param payments the payments and corrections in the order they were recorded; the balance is in the header
 * @param actions what a user may do with the order now, by the aggregate's rules; who may do it is a separate
 *     permission check. Empty from {@link OrderQueries}
 */
public record OrderCard(
        BoardRow order,
        IntakeNotes intake,
        Diagnosis diagnosis,
        EstimateApproval approval,
        List<Item> items,
        List<StatusEntry<OrderStatus>> history,
        List<DueDateMove> dueDateMoves,
        List<EarlierDiagnosis> earlierDiagnoses,
        List<Told> told,
        List<PaymentLine> payments,
        Set<OrderAction> actions) {

    public static final String DIAGNOSIS_MISSING = "order.diagnosis.missing";
    public static final String ESTIMATE_EMPTY = "order.estimate.empty";

    public OrderCard {
        items = List.copyOf(items);
        history = List.copyOf(history);
        dueDateMoves = List.copyOf(dueDateMoves);
        earlierDiagnoses = List.copyOf(earlierDiagnoses);
        told = List.copyOf(told);
        payments = List.copyOf(payments);
        actions = Set.copyOf(actions);
    }

    public OrderCard withSubjectName(String name) {
        return new OrderCard(
                order.withSubjectName(name),
                intake,
                diagnosis,
                approval,
                items,
                history,
                dueDateMoves,
                earlierDiagnoses,
                told,
                payments,
                actions);
    }

    /** The card with the actions available on the order and on each of its items. */
    public OrderCard withActions(Set<OrderAction> orderActions, Function<WorkItemId, Set<WorkItemAction>> itemActions) {
        return new OrderCard(
                order,
                intake,
                diagnosis,
                approval,
                items.stream()
                        .map(item -> item.withActions(itemActions.apply(item.id())))
                        .toList(),
                history,
                dueDateMoves,
                earlierDiagnoses,
                told,
                payments,
                orderActions);
    }

    /** Which report {@link #diagnosis()} is, counted from one; zero before the first. */
    public int diagnosisVersion() {
        return earlierDiagnoses.size() + (diagnosis == null ? 0 : 1);
    }

    /**
     * What still keeps the estimate from going to the customer, as the message keys the order refuses it with and in
     * the order it checks them. Empty once it may be submitted, and outside the diagnosis.
     */
    public List<String> missingForEstimate() {
        if (order.status() != OrderStatus.DIAGNOSIS) {
            return List.of();
        }
        List<String> missing = new ArrayList<>();
        if (diagnosis == null) {
            missing.add(DIAGNOSIS_MISSING);
        }
        if (!order.hasWork()) {
            missing.add(ESTIMATE_EMPTY);
        }
        return List.copyOf(missing);
    }

    /**
     * What the mechanic found.
     *
     * @param fee the diagnosis charge, not part of the estimate
     * @param byName the display name of the mechanic, {@code null} if the account is unknown
     */
    public record Diagnosis(String findings, Money fee, UserId by, String byName, Instant at) {}

    /**
     * A move of the order's promised due date.
     *
     * @param byName the display name of the staff member, {@code null} if the account is unknown
     */
    public record DueDateMove(LocalDate from, LocalDate to, UserId by, String byName, Instant at) {}

    /**
     * A diagnosis that was changed later.
     *
     * @param before what was recorded until then
     * @param byName the display name of who changed it, {@code null} if the account is unknown
     * @param at when it was changed
     */
    public record EarlierDiagnosis(Diagnosis before, UserId by, String byName, Instant at) {}

    /**
     * The customer was told that the vehicle is ready.
     *
     * @param byName the display name of who told them, {@code null} if the account is unknown
     */
    public record Told(ContactChannel channel, UserId by, String byName, Instant at) {}

    /**
     * An entry of the money taken for the order.
     *
     * @param receiptNumber the number of the external fiscal receipt, {@code null} if none was noted
     * @param note {@code null} if none was given
     * @param byName the display name of the staff member, {@code null} if the account is unknown
     */
    public record PaymentLine(
            PaymentKind kind,
            Money amount,
            PaymentMethod method,
            String receiptNumber,
            String note,
            UserId by,
            String byName,
            Instant at) {}

    /**
     * The approval of the original estimate or of one extra work item.
     *
     * @param approvedBy who approved for the customer; {@code null} for an automatic approval
     * @param total the amount approved at the time of the decision
     * @param recordedByName the display name of the staff member who recorded it, {@code null} if unknown
     */
    public record EstimateApproval(
            ApprovalChannel channel,
            String approvedBy,
            Money total,
            UserId recordedBy,
            String recordedByName,
            Instant at) {}

    /**
     * One work item.
     *
     * @param serviceTypeName the service as it was called when the item was added, {@code null} if it is unknown
     * @param total labour plus all parts
     * @param approval the extra work approval, {@code null} when none was recorded
     * @param actions what a user may do with the item now; empty from {@link OrderQueries}
     */
    public record Item(
            WorkItemId id,
            long serviceTypeId,
            String serviceTypeName,
            WorkItemStatus status,
            Money labour,
            List<Part> parts,
            Money total,
            EstimateApproval approval,
            List<StatusEntry<WorkItemStatus>> history,
            Set<WorkItemAction> actions) {

        public Item {
            parts = List.copyOf(parts);
            history = List.copyOf(history);
            actions = Set.copyOf(actions);
        }

        Item withActions(Set<WorkItemAction> available) {
            return new Item(
                    id, serviceTypeId, serviceTypeName, status, labour, parts, total, approval, history, available);
        }
    }

    /**
     * A spare part on a work item.
     *
     * @param spareName the spare as it was called when the part was added, {@code null} if it is unknown
     * @param unitPrice the price when the part was added
     * @param total the unit price times the quantity
     */
    public record Part(long spareId, String spareName, int quantity, Money unitPrice, Money total) {}
}
