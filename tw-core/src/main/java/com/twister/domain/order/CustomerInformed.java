package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;

/**
 * Tells listeners that staff told the customer the vehicle is ready. The order's activity log keeps the record,
 * {@link CustomerTold}.
 *
 * @param by the staff member who told them
 */
public record CustomerInformed(OrderId orderId, UserId by, Instant occurredAt) implements OrderEvent {}
