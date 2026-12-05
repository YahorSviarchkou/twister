package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** The diagnosis found nothing to repair; the vehicle is ready to be handed back. */
public record CloseWithoutRepair(OrderId orderId) {}
