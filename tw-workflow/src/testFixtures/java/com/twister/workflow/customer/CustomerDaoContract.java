package com.twister.workflow.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.dao.CustomerDao;
import org.junit.jupiter.api.Test;

/** The searches of {@link CustomerDao}, the same for the in-memory fake the scenarios run on and the storage adapter. */
public abstract class CustomerDaoContract {

    /** A new, empty store for each test. */
    protected abstract CustomerDao customers();

    @Test
    void findsSortedBySurnameNameAndPatronymicWithoutOneFirst() {
        CustomerDao customers = customers();
        Customer sergeevna = customers.save(customer("Petrova", "Anna", "Sergeevna"));
        Customer ivanovna = customers.save(customer("Petrova", "Anna", "Ivanovna"));
        Customer alla = customers.save(customer("Petrova", "Alla", "Petrovna"));
        Customer none = customers.save(customer("Petrova", "Anna", null));
        Customer orlova = customers.save(customer("Orlova", "Vera", null));

        assertThat(customers.find(new CustomerFilter(null, null), 10))
                .containsExactly(orlova, alla, none, ivanovna, sergeevna);
        assertThat(customers.find(new CustomerFilter("петрова", null), 10)).isEmpty();
        assertThat(customers.find(new CustomerFilter("PETROVA sergeevna", null), 10))
                .containsExactly(sergeevna);
    }

    private static Customer customer(String surname, String name, String patronymic) {
        return new Customer(CustomerId.newId(), surname, name, patronymic, null, null);
    }
}
