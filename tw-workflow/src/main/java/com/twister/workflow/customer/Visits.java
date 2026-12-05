package com.twister.workflow.customer;

import java.time.Instant;

/**
 * The orders of one customer.
 *
 * @param orders how many orders were opened for the customer, cancelled ones included
 * @param last when the customer last brought or took a vehicle: the latest acceptance or handover of their orders,
 *     {@code null} without orders
 */
public record Visits(int orders, Instant last) {

    public static final Visits NONE = new Visits(0, null);
}
