package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;

/**
 * A mechanic takes a finished work item back into work, before the vehicle is handed over.
 *
 * @param expectedVersion the {@link BoardRow#version()} the user saw when confirming, else {@code order.stale}
 * @param reason why, for the history
 */
public record ReopenWorkItem(OrderId orderId, WorkItemId itemId, long expectedVersion, String reason) {}
