package com.twister.workflow.customer;

/**
 * The front desk registers a new customer at intake.
 *
 * @param surname required, like the name; the patronymic, phone and email may be blank
 * @param phone as typed: spaces, dashes and brackets are dropped, a leading {@code +} is kept
 */
public record RegisterCustomer(String surname, String name, String patronymic, String phone, String email) {}
