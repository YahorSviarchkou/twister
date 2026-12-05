package com.twister.workflow.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.dao.CustomerDao;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/** Customers by id, searched like the SQLite adapter does. */
public class InMemoryCustomerDao implements CustomerDao {

    private final Map<CustomerId, Customer> stored = new HashMap<>();

    /** Stores a new customer and returns its id. */
    public CustomerId register(String surname) {
        var customer = new Customer(CustomerId.newId(), surname, "Anna", "Petrovna", "+375291234567", null);
        save(customer);
        return customer.id();
    }

    @Override
    public Optional<Customer> findById(CustomerId id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public List<Customer> find(CustomerFilter filter, int limit) {
        return stored.values().stream()
                .filter(customer -> matchesName(customer, filter.name()))
                .filter(customer -> matchesPhone(customer, filter.phoneDigits()))
                .sorted(Comparator.comparing(Customer::surname).thenComparing(Customer::name))
                .limit(limit)
                .toList();
    }

    @Override
    public Customer save(Customer customer) {
        stored.put(customer.id(), customer);
        return customer;
    }

    @Override
    public void deleteById(CustomerId customerId) {
        stored.remove(customerId);
    }

    public int count() {
        return stored.size();
    }

    private static boolean matchesName(Customer customer, String words) {
        if (words == null || words.isBlank()) {
            return true;
        }
        return Arrays.stream(words.strip().split("\\s+"))
                .allMatch(word -> Stream.of(customer.surname(), customer.name(), customer.patronymic())
                        .filter(Objects::nonNull)
                        .anyMatch(part -> lower(part).contains(lower(word))));
    }

    private static boolean matchesPhone(Customer customer, String digits) {
        return digits == null
                || digits.isBlank()
                || (customer.phone() != null && customer.phone().contains(digits));
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
