package com.twister.domain.order;

import java.time.Instant;

/**
 * The diagnosis was recorded or a job was added to the estimate, so what the customer is charged may be another
 * amount than an open screen shows.
 */
public record ChargesChanged(OrderId orderId, Instant occurredAt) implements OrderEvent {}
