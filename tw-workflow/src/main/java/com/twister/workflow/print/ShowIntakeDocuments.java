package com.twister.workflow.print;

import com.twister.domain.order.OrderId;

/** Staff print the intake receipt and the order tag of an order, right after the intake or again later. */
public record ShowIntakeDocuments(OrderId orderId) {}
