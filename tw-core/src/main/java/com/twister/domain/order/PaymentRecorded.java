package com.twister.domain.order;

import java.time.Instant;

/** An entry was added to the payments of the order. */
public record PaymentRecorded(OrderId orderId, Payment payment, Instant occurredAt) implements OrderEvent {}
