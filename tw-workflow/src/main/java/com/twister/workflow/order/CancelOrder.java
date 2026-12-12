package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/**
 * The order stops, for example because the customer declined the estimate.
 *
 * @param expectedVersion the {@link BoardRow#version()} the user saw when confirming; a cancellation cannot be undone,
 *     so any change since then refuses it with {@code order.stale}
 */
public record CancelOrder(OrderId orderId, long expectedVersion, String reason) {}
