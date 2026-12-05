package com.twister.workflow.order;

import com.twister.domain.order.OrderId;

/** A mechanic starts looking at the vehicle. */
public record StartDiagnosis(OrderId orderId) {}
