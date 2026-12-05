package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

/**
 * A work item of the order moved from one status to another.
 *
 * @param by the staff member whose action caused the change
 */
public record WorkItemStatusChanged(
        OrderId orderId, WorkItemId itemId, WorkItemStatus from, WorkItemStatus to, UserId by, Instant occurredAt)
        implements DomainEvent {}
