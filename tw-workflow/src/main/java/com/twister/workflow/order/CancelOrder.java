package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** The order stops, for example because the customer declined the estimate. */
public record CancelOrder(OrderId orderId, String reason) {}
