package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;

/**
 * A mechanic moves one work item; the order follows its items by itself.
 *
 * @param expectedStatus the item's status the user saw, else {@code order.workItem.stale}
 * @param expectedVersion the {@link BoardRow#version()} the user saw; only {@link WorkItemAction#CANCEL}, which cannot
 *     be undone, needs it unchanged, else {@code order.stale}
 */
public record ChangeWorkItemStatus(
        OrderId orderId,
        WorkItemId itemId,
        WorkItemStatus expectedStatus,
        WorkItemAction action,
        long expectedVersion) {}
