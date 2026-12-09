package com.twister.domain.order;

import com.twister.domain.shared.Money;
import java.time.Instant;

/** A work item added during repair that needs a customer decision. */
public record ExtraWorkProposed(OrderId orderId, WorkItemId itemId, Money total, Instant occurredAt)
        implements OrderEvent {}
