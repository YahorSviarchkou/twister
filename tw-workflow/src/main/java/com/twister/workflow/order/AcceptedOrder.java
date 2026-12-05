package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;

/** The new order and the number printed on the receipt and the tag. */
public record AcceptedOrder(OrderId id, OrderNumber number) {}
