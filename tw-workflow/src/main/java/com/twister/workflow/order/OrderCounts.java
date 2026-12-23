package com.twister.workflow.order;

import com.twister.domain.order.OrderStatus;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Counts of orders still in the workshop, in enum order with zeros for absent statuses. The overdue and due today
 * counts are disjoint and cover only orders whose work is unfinished.
 */
public record OrderCounts(Map<OrderStatus, Integer> byStatus, int overdue, int dueToday) {

    private static final Set<OrderStatus> WORKSHOP_STATUSES = EnumSet.of(
            OrderStatus.ACCEPTED,
            OrderStatus.DIAGNOSIS,
            OrderStatus.APPROVAL,
            OrderStatus.IN_PROGRESS,
            OrderStatus.WAITING_FOR_PARTS,
            OrderStatus.READY);

    public OrderCounts {
        Map<OrderStatus, Integer> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : WORKSHOP_STATUSES) {
            counts.put(status, Objects.requireNonNullElse(byStatus.get(status), 0));
        }
        byStatus = Collections.unmodifiableMap(counts);
    }
}
