package com.twister.workflow.print;

import com.twister.domain.order.OrderId;

/** Staff print for the customer what was done for an order and what it cost, at the handover or any time later. */
public record ShowWorkReceipt(OrderId orderId) {}
