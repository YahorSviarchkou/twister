package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/**
 * Takes an estimate nobody approved, or an order closed without repair, back to the diagnosis to be corrected.
 *
 * @param expectedVersion the {@link BoardRow#version()} the user saw when confirming, else {@code order.stale}
 * @param reason why, for the history
 */
public record ReturnToDiagnosis(OrderId orderId, long expectedVersion, String reason) {}
