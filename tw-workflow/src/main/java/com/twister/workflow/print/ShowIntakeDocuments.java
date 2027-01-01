package com.twister.workflow.print;

import com.twister.domain.order.OrderId;

/**
 * Staff print the intake receipt and the order tag of an order, right after the intake or again later.
 *
 * @param reprint whether it is printed again later; the receipt then says so with the date
 */
public record ShowIntakeDocuments(OrderId orderId, boolean reprint) {}
