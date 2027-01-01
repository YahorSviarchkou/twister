package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/**
 * The front desk hands the vehicle back to the customer.
 *
 * @param expectedVersion the version of the order the user saw, see {@link BoardRow#version()}
 * @param payment what the customer pays now, {@code null} if nothing
 * @param debtReason why the vehicle goes without full payment, required if something is still owed
 */
public record HandOverOrder(OrderId orderId, long expectedVersion, PaymentEntry payment, String debtReason) {}
