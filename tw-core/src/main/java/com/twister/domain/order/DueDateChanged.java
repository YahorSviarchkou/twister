package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Staff moved the day the vehicle is promised back. The order keeps only its current due date, and its history holds
 * only status changes, so this event is the record of the change.
 *
 * @param from the previous due date
 * @param to the new due date
 * @param by the staff member who moved it
 */
// TODO(discuss): nothing stores this event yet, so who moved a due date and when is lost once it is published;
// persist an order activity log if the workshop needs to look it up later.
public record DueDateChanged(OrderId orderId, LocalDate from, LocalDate to, UserId by, Instant occurredAt)
        implements DomainEvent {}
