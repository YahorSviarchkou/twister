package com.twister.domain.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A vehicle was accepted for repair and the order got its number.
 *
 * @param dueDate the day the vehicle is promised back
 */
public record OrderAccepted(
        OrderId orderId,
        OrderNumber number,
        CustomerId customerId,
        SubjectId subjectId,
        LocalDate dueDate,
        Instant occurredAt)
        implements DomainEvent {}
