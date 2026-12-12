package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;

/** The order stops, for example because the customer declined the estimate. */
public record CancelOrder(OrderId orderId, OrderStatus expectedStatus, String reason) {}
