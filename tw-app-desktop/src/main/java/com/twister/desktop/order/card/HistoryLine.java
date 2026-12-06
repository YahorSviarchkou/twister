package com.twister.desktop.order.card;

import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.StatusEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * One status change in the history of the card: of the order or of one of its work items.
 *
 * @param byName the display name of the staff member, {@code null} if the account is unknown
 * @param itemNumber the position of the work item on the card, from 1; {@code 0} for the order itself
 * @param itemName the service of the work item; {@code null} for the order and for an unknown service
 * @param fromKey the message key of the status before, {@code null} for the first entry
 * @param note free text, for example the reason of a cancellation
 */
public record HistoryLine(
        Instant at, String byName, int itemNumber, String itemName, String fromKey, String toKey, String note) {

    /**
     * The changes of the order and of all its items, newest first. Several changes often share one moment, as the
     * order follows its items in the same step: those keep the order of their own history, and the order's change
     * comes after the changes of its items.
     */
    static List<HistoryLine> of(OrderCard card) {
        List<HistoryLine> lines = new ArrayList<>();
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
                entry.note());
    }
}
