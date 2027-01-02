package com.twister.domain.customer;

import java.util.Objects;

/**
 * A person who brings vehicles to the workshop. The customer does not list their vehicles: a vehicle refers to its
 * owner by {@link CustomerId}, so vehicle concepts stay in the vehicle package (see tw-docs/adr/0005).
 *
 * @param patronymic {@code null} when the customer has none or did not give it; the same for phone and email
 * @param phone only digits and a leading {@code +}, as the use cases store it
 * @param version the number of stored changes this copy was read after, zero for one not stored yet; storage refuses a
 *     copy that is out of date
 */
public record Customer(
        CustomerId id, String surname, String name, String patronymic, String phone, String email, long version) {

    public Customer {
        Objects.requireNonNull(id, "id");
    }

    /** A customer not stored yet. */
    public Customer(CustomerId id, String surname, String name, String patronymic, String phone, String email) {
        this(id, surname, name, patronymic, phone, email, 0);
    }
}
