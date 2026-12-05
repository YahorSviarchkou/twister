package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** The front desk hands the vehicle back to the customer. */
public record HandOverOrder(OrderId orderId) {}
