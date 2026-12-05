package com.twister.domain.order;

import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

/** The customer, or the "no call needed" threshold, approved the estimate; the repair can start. */
public record EstimateApproved(OrderId orderId, Approval approval, Instant occurredAt) implements DomainEvent {}
