package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** Staff open the card of one order. */
public record OpenOrder(OrderId orderId) {}
