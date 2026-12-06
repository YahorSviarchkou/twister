package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;

/** Staff open one customer's card, for example right after registering them or adding a vehicle. */
public record ShowCustomer(CustomerId customer) {}
