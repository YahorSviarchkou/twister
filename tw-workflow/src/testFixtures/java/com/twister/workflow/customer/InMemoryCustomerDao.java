package com.twister.workflow.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.shared.TextFolding;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Customers by id, searched like the SQLite adapter does. A customer is registered at the clock's instant when first
 * saved; the last visits for {@link #findRecentFirst} come from {@link #visitsFrom}, none until it is called.
 */
public class InMemoryCustomerDao implements CustomerDao {

    private final Map<CustomerId, Customer> stored = new HashMap<>();
    private final Map<CustomerId, Registration> registrations = new HashMap<>();
    private final Clock clock;
    private CustomerVisits visits = customers -> Map.of();
    private int registered;

    public InMemoryCustomerDao() {
        this(Clock.systemUTC());
    }

    public InMemoryCustomerDao(Clock clock) {
        this.clock = clock;
    }

    /** Where the last visits come from, as the SQLite adapter reads them from the orders. */
    public void visitsFrom(CustomerVisits visits) {
        this.visits = Objects.requireNonNull(visits);
    }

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
                .sorted(Comparator.comparing(Customer::surname)
                        .thenComparing(Customer::name)
                        .thenComparing(Customer::patronymic, Comparator.nullsFirst(Comparator.naturalOrder())))
                .limit(limit)
                .toList();
    }

    // A test clock often stands still, so equal instants go to the later registration; the SQLite adapter's clock
    // moves, and it breaks the rare tie by id.
    @Override
    public List<Customer> findRecentFirst(int offset, int limit) {
        Map<CustomerId, Visits> visited = visits.forCustomers(stored.keySet());
        Comparator<Customer> recency = Comparator.comparing((Customer customer) -> lastSeen(customer, visited))
                .thenComparing(customer -> registrations.get(customer.id()).sequence());
        return stored.values().stream()
                .sorted(recency.reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public int count() {
        return stored.size();
    }

    @Override
    public Customer save(Customer customer) {
        Customer before = stored.get(customer.id());
        if (customer.version() != (before == null ? 0 : before.version())) {
            throw new StaleDataException("customer", customer.id());
        }
        // Like the SQLite adapter, only a real change counts.
        Customer saved = before == null || before.equals(customer) ? customer : next(customer);
        stored.put(saved.id(), saved);
        registrations.computeIfAbsent(saved.id(), id -> new Registration(clock.instant(), registered++));
        return saved;
    }

    private static Customer next(Customer customer) {
        return new Customer(
                customer.id(),
                customer.surname(),
                customer.name(),
                customer.patronymic(),
                customer.phone(),
                customer.email(),
                customer.version() + 1);
    }

    /** For a test whose customer is gone; the app deletes nobody. */
    public void deleteById(CustomerId customerId) {
        stored.remove(customerId);
        registrations.remove(customerId);
    }

    private Instant lastSeen(Customer customer, Map<CustomerId, Visits> visited) {
        Visits visits = visited.get(customer.id());
        return visits != null && visits.last() != null
                ? visits.last()
                : registrations.get(customer.id()).at();
    }

    private static boolean matchesName(Customer customer, String words) {
        if (words == null || words.isBlank()) {
            return true;
        }
        return Arrays.stream(words.strip().split("\\s+"))
                .map(TextFolding::fold)
                .allMatch(word -> Stream.of(customer.surname(), customer.name(), customer.patronymic())
                        .filter(Objects::nonNull)
                        .anyMatch(part -> TextFolding.fold(part).contains(word)));
    }

    private static boolean matchesPhone(Customer customer, String digits) {
        return digits == null
                || digits.isBlank()
                || (customer.phone() != null && customer.phone().contains(digits));
    }

    private record Registration(Instant at, int sequence) {}
}
