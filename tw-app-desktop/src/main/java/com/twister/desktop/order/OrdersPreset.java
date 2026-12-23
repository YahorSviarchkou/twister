package com.twister.desktop.order;

import com.twister.desktop.shared.ui.StatusLook;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.order.DueFilter;
import java.util.Set;

/**
 * A ready-made filter another screen opens the orders table with, such as the overdue orders. While it is active it
 * replaces the status groups of the table.
 *
 * @param statuses empty for any status
 * @param due {@code null} for any due date
 * @param nameKey the message key of its name, which the table shows on a chip that removes it
 */
public record OrdersPreset(Set<OrderStatus> statuses, DueFilter due, String nameKey) {

    public OrdersPreset {
        statuses = Set.copyOf(statuses);
    }

    public static OrdersPreset of(OrderStatus status) {
        return new OrdersPreset(Set.of(status), null, StatusLook.of(status).messageKey());
    }

    /** Unfinished orders by their due date; {@link DueFilter} leaves out those whose work is done. */
    public static OrdersPreset of(DueFilter due) {
        return new OrdersPreset(Set.of(), due, "orders.due." + due.name());
    }
}
