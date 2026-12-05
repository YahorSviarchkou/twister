package com.twister.domain.order;

import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

public record EstimateApproved(OrderId orderId, Approval approval, Instant occurredAt) implements DomainEvent {}
