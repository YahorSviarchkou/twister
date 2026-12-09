package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;

public record DeclineExtraWork(OrderId orderId, WorkItemId itemId, String note) {}
