package com.twister.desktop.order;

import com.twister.domain.order.OrderStatus;
import java.util.EnumSet;
import java.util.Set;

/** The status filters of the orders table: the work still going on, and the three ways an order ends up. */
public enum StatusGroup {
    /**
     * Everything before the work is done. These are also the statuses an order can be cancelled from
     * (tw-docs/diagrams/state-order.mmd).
     */
    ACTIVE(EnumSet.of(
            OrderStatus.ACCEPTED,
            OrderStatus.DIAGNOSIS,
            OrderStatus.APPROVAL,
            OrderStatus.IN_PROGRESS,
            OrderStatus.WAITING_FOR_PARTS)),
    READY(EnumSet.of(OrderStatus.READY)),
    HANDED_OVER(EnumSet.of(OrderStatus.HANDED_OVER)),
    CANCELLED(EnumSet.of(OrderStatus.CANCELLED));

    private final Set<OrderStatus> statuses;

    StatusGroup(Set<OrderStatus> statuses) {
        this.statuses = statuses;
    }

    public Set<OrderStatus> statuses() {
        return EnumSet.copyOf(statuses);
    }

    public boolean contains(OrderStatus status) {
        return statuses.contains(status);
    }
}
