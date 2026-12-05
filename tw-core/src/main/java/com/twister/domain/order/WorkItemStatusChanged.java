package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

public record WorkItemStatusChanged(
        OrderId orderId, WorkItemId itemId, WorkItemStatus from, WorkItemStatus to, UserId by, Instant occurredAt)
        implements DomainEvent {}
