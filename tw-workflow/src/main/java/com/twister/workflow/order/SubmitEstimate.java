package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** The estimate goes to the customer; below the workshop's threshold it is approved at once. */
public record SubmitEstimate(OrderId orderId) {}
