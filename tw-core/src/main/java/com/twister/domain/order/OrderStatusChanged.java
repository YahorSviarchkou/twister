package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

/**
 * The order moved from one status to another, by a user action or because its work items changed.
 *
 * @param by the staff member whose action caused the change
 */
public record OrderStatusChanged(OrderId orderId, OrderStatus from, OrderStatus to, UserId by, Instant occurredAt)
        implements DomainEvent {}
