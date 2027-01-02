package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;

/**
 * The front desk corrects a customer's details. Every detail is replaced, by the same rules as {@link RegisterCustomer}:
 * a blank patronymic, phone or email is removed.
 *
 * @param version of the customer the front desk saw, see {@link CustomerMatch#version()}
 */
public record UpdateCustomer(
        CustomerId id, long version, String surname, String name, String patronymic, String phone, String email) {}
