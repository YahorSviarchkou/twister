package com.twister.domain.order;

import com.twister.domain.shared.DomainEvent;
import com.twister.domain.shared.Money;
import java.time.Instant;

/** The estimate waits for the customer's approval. */
public record EstimateReady(OrderId orderId, Money total, Instant occurredAt) implements DomainEvent {}
