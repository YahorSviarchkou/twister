package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Texts;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Digits;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * The steps registering and changing a customer share: only someone with {@link Permission#CUSTOMER_MANAGE} may do
 * it, and the details are cleaned and checked the same way.
 */
@Component
class CustomerChanges {

    // Only catches typos such as a missing @ or domain; the address itself is not verified.
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final int NAME_MAX = 80;
    private static final int EMAIL_MAX = 250;

    private final CustomerDao customers;
    private final CurrentActor actor;
    private final AccessPolicy access;

    CustomerChanges(CustomerDao customers, CurrentActor actor, AccessPolicy access) {
        this.customers = customers;
        this.actor = actor;
        this.access = access;
    }

    void requireManager() {
        access.require(actor.current(), Permission.CUSTOMER_MANAGE);
    }

    /**
     * The customer with these details, trimmed, with blank optional details as {@code null} and the phone
     * {@linkplain Phones#normalised(String) normalised}.
     *
     * @param stored the customer as registered, whose texts are kept at any length; {@code null} for a new one
     * @throws DomainException if the surname or name is missing, a text is too long, the phone or email is malformed, or another customer
     *     has the same phone
     */
    Customer checked(
            Customer stored,
            CustomerId id,
            long version,
            String surname,
            String name,
            String patronymic,
            String phone,
            String email) {
        String cleanSurname = clean(surname, stored, Customer::surname, "surname", NAME_MAX);
        if (cleanSurname == null) {
            throw new DomainException("customer.surname.missing");
        }
        String cleanName = clean(name, stored, Customer::name, "name", NAME_MAX);
        if (cleanName == null) {
            throw new DomainException("customer.name.missing");
        }
        String cleanPhone = Phones.normalised(phone);
        if (cleanPhone != null && takenByAnother(id, Digits.of(cleanPhone))) {
            throw new DomainException("customer.phone.taken", cleanPhone);
        }
        String cleanEmail = clean(email, stored, Customer::email, "email", EMAIL_MAX);
        if (cleanEmail != null && !EMAIL.matcher(cleanEmail).matches()) {
            throw new DomainException("customer.email.invalid", cleanEmail);
        }
        return new Customer(
                id,
                cleanSurname,
                cleanName,
                clean(patronymic, stored, Customer::patronymic, "patronymic", NAME_MAX),
                cleanPhone,
                cleanEmail,
                version);
    }

    // The same digits with or without a leading plus are one number.
    private boolean takenByAnother(CustomerId id, String digits) {
        return customers.find(new CustomerFilter(null, digits), Integer.MAX_VALUE).stream()
                .anyMatch(other -> !other.id().equals(id)
                        && other.phone() != null
                        && Digits.of(other.phone()).equals(digits));
    }

    private static String clean(String text, Customer stored, Function<Customer, String> kept, String field, int max) {
        return Texts.limited(text, stored == null ? null : kept.apply(stored), max, "customer." + field + ".tooLong");
    }
}
