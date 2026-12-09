package com.twister.workflow.order;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;

public record ApproveExtraWork(OrderId orderId, WorkItemId itemId, ApprovalChannel channel, String approvedBy) {}
