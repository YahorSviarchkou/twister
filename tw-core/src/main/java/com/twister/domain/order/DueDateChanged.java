package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Tells listeners that staff moved the day the vehicle is promised back. The order's activity log keeps the record.
 *
 * @param from the previous due date
 * @param to the new due date
 * @param by the staff member who moved it
 */
public record DueDateChanged(OrderId orderId, LocalDate from, LocalDate to, UserId by, Instant occurredAt)
        implements OrderEvent {}
