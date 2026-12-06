package com.twister.workflow.reference;

import com.twister.domain.shared.Money;

/**
 * The owner adds a service to the price list.
 *
 * @param name required and unique, ignoring case
 * @param description may be blank
 * @param price required; zero is allowed for a free service
 */
public record AddServiceType(String name, String description, Money price) {}
