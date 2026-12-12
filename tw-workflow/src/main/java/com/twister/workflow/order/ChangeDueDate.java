package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import java.time.LocalDate;

/**
 * The front desk moves the day the vehicle is promised back, for example when parts are late.
 *
 * @param expectedDueDate the due date the user saw; if someone moved it meanwhile, the move is refused with
 *     {@code order.dueDate.changed}
 * @param dueDate the new day, in the workshop's calendar; not before today
 */
public record ChangeDueDate(OrderId orderId, LocalDate expectedDueDate, LocalDate dueDate) {}
