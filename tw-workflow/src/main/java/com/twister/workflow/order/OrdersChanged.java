package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import java.util.Set;

/**
 * Orders changed and the change is committed: screens that show them, such as the board and an open order card,
 * read them again. A plain application event, so screens need not know the domain events.
 */
public record OrdersChanged(Set<OrderId> orders) {

    public OrdersChanged {
        orders = Set.copyOf(orders);
    }
}
