package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;

/**
 * A mechanic takes a finished work item back into work, before the vehicle is handed over.
 *
 * @param reason why, for the history
 */
public record ReopenWorkItem(OrderId orderId, WorkItemId itemId, String reason) {}
