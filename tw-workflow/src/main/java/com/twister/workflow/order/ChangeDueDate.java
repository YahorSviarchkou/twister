package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import java.time.LocalDate;

/**
 * The front desk moves the day the vehicle is promised back, for example when parts are late.
 *
 * @param dueDate the new day, in the workshop's calendar; not before today
 */
public record ChangeDueDate(OrderId orderId, OrderStatus expectedStatus, LocalDate dueDate) {}
