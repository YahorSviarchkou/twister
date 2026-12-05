package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

public record OrderStatusChanged(OrderId orderId, OrderStatus from, OrderStatus to, UserId by, Instant occurredAt)
        implements DomainEvent {}
