package com.twister.workflow.order;

import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.OrderId;

/** The front desk told the customer that the vehicle is ready. */
public record RecordCustomerTold(OrderId orderId, ContactChannel channel) {}
