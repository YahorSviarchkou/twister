package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/**
 * The front desk records money taken for an order, or takes an entry back with a correction.
 *
 * @param expectedVersion the version of the order the user saw, see {@link BoardRow#version()}
 */
public record RecordPayment(OrderId orderId, long expectedVersion, PaymentEntry entry) {}
