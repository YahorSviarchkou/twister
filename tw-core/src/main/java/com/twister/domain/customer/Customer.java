package com.twister.domain.customer;

import java.util.Objects;

/**
 * A person who brings vehicles to the workshop. The customer does not list their vehicles: a vehicle refers to its
 * owner by {@link CustomerId}, so vehicle concepts stay in the vehicle package (see tw-docs/adr/0005).
 */
public record Customer(CustomerId id, String surname, String name, String patronymic, String phone, String email) {

    public Customer {
        Objects.requireNonNull(id, "id");
    }
}
