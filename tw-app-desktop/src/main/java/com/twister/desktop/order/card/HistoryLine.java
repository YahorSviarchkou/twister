package com.twister.desktop.order.card;

import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.StatusEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An order activity or a status change of the order or one of its work items.
 *
 * @param byName the display name of the staff member, {@code null} if the account is unknown
 * @param itemNumber the position of the work item on the card, from 1; {@code 0} for the order itself
 * @param itemName the service of the work item; {@code null} for the order and for an unknown service
 * @param fromKey the message key of the previous status, {@code null} for an initial status or a change
 *     beyond the status
 * @param toKey the message key of the new status, {@code null} for a change beyond the status
 * @param note free text, for example the reason of a cancellation
 * @param dueDateMove the date change, {@code null} for another change
 * @param earlierDiagnosis the diagnosis before a change of it, {@code null} for another change
 * @param told that the customer was told of the ready vehicle, {@code null} for another change
 */
public record HistoryLine(
        Instant at,
        String byName,
        int itemNumber,
        String itemName,
        String fromKey,
        String toKey,
        String note,
        OrderCard.DueDateMove dueDateMove,
        OrderCard.EarlierDiagnosis earlierDiagnosis,
        OrderCard.Told told) {

    /**
     * The changes of the order and of all its items, newest first. At equal times, order status changes appear
     * first, followed by item status changes, messages to the customer, changes of the diagnosis and due date moves. Within each history the latest entry comes first.
     */
    static List<HistoryLine> of(OrderCard card) {
        List<HistoryLine> lines = new ArrayList<>();
        for (OrderCard.DueDateMove move : card.dueDateMoves()) {
            lines.add(new HistoryLine(move.at(), move.byName(), 0, null, null, null, null, move, null, null));
        }
        for (OrderCard.EarlierDiagnosis change : card.earlierDiagnoses()) {
            lines.add(new HistoryLine(
                    change.at(),
                    change.byName(),
                    0,
                    null,
                    null,
                    null,
                    change.before().findings(),
                    null,
                    change,
                    null));
        }
        for (OrderCard.Told told : card.told()) {
            lines.add(new HistoryLine(told.at(), told.byName(), 0, null, null, null, null, null, null, told));
        }
        List<OrderCard.Item> items = card.items();
        for (int index = 0; index < items.size(); index++) {
            OrderCard.Item item = items.get(index);
            for (StatusEntry<?> entry : item.history()) {
                lines.add(line(entry, index + 1, item.serviceTypeName(), "workItem.status."));
            }
        }
        for (StatusEntry<?> entry : card.history()) {
            lines.add(line(entry, 0, null, "order.status."));
        }
        // A stable sort keeps the order of equal moments; reversing it puts the latest of them first.
        lines.sort(Comparator.comparing(HistoryLine::at));
        return lines.reversed();
    }

    /** Whether the line is about the order, not one of its items. */
    public boolean ofOrder() {
        return itemNumber == 0;
    }

    private static HistoryLine line(StatusEntry<?> entry, int itemNumber, String itemName, String keyPrefix) {
        return new HistoryLine(
                entry.at(),
                entry.byName(),
                itemNumber,
                itemName,
                entry.from() == null ? null : keyPrefix + ((Enum<?>) entry.from()).name(),
                keyPrefix + ((Enum<?>) entry.to()).name(),
                entry.note(),
                null,
                null,
                null);
    }
}
