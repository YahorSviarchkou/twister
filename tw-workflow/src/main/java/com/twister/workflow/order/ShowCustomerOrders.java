package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;

/** Staff look through every order of one customer, for the customer card. */
public record ShowCustomerOrders(CustomerId customer) {}
