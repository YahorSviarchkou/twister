package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/**
 * Staff record that the customer declined the whole estimate: nothing is repaired, and the vehicle waits to be
 * collected.
 *
 * @param expectedVersion the {@link BoardRow#version()} the user saw when confirming; the cancelled items do not
 *     come back, so any change since then refuses it with {@code order.stale}
 * @param reason why, as the customer told it
 */
public record DeclineEstimate(OrderId orderId, long expectedVersion, String reason) {}
