package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;

/** A mechanic moves one work item; the order follows its items by itself. */
public record ChangeWorkItemStatus(OrderId orderId, WorkItemId itemId, WorkItemAction action) {}
