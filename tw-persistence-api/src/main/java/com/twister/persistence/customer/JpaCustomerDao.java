package com.twister.persistence.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.specification.CustomerSpecification;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.StaleDataException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CustomerDao} on the {@code customers} table. A save copies the customer into the stored row, so its audit
 * fields stay, refuses a copy read before the last change, and flushes at once: an order saved with plain JDBC in the same transaction must see the
 * row for its foreign key. The most recent customers are read with plain SQL, joined with the visits {@link
 * JdbcCustomerVisits} counts.
 */
public class JpaCustomerDao implements CustomerDao {

    private static final Sort BY_NAME = Sort.by("surname", "name", "patronymic");

    // Instants are fixed-width UTC text (StoredInstants), so the last visit and the registration compare as text.
    private static final String RECENT_FIRST =
            "SELECT c.id, c.surname, c.name, c.patronymic, c.phone, c.email, c.version"
                    + " FROM customers c LEFT JOIN (SELECT o.customer_id, max(h.changed_at) AS last_visit"
                    + JdbcCustomerVisits.VISITS + " GROUP BY o.customer_id) v ON v.customer_id = c.id"
                    + " ORDER BY coalesce(v.last_visit, c.created_at) DESC, c.id DESC LIMIT :limit OFFSET :offset";

    private final CustomerRepository repository;
    private final JdbcClient jdbc;

    public JpaCustomerDao(CustomerRepository repository, DataSource dataSource) {
        this.repository = repository;
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Customer> findById(CustomerId id) {
        return repository.findById(id.value()).map(JpaCustomerDao::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Customer> find(CustomerFilter filter, int limit) {
        return repository
                .findBy(
                        CustomerSpecification.search(filter),
                        query -> query.sortBy(BY_NAME).limit(limit).all())
                .stream()
                .map(JpaCustomerDao::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Customer> findRecentFirst(int offset, int limit) {
        return jdbc.sql(RECENT_FIRST)
                .param("offset", offset)
                .param("limit", limit)
                .query((row, number) -> new Customer(
                        new CustomerId(UUID.fromString(row.getString("id"))),
                        row.getString("surname"),
                        row.getString("name"),
                        row.getString("patronymic"),
                        row.getString("phone"),
                        row.getString("email"),
                        row.getLong("version")))
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public int count() {
        return Math.toIntExact(repository.count());
    }

    @Override
    @Transactional
    public Customer save(Customer customer) {
        Optional<CustomerEntity> stored = repository.findById(customer.id().value());
        if (customer.version() != stored.map(CustomerEntity::getVersion).orElse(0L)) {
            throw new StaleDataException("customer", customer.id());
        }
        CustomerEntity entity = stored.orElseGet(
                () -> CustomerEntity.builder().id(customer.id().value()).build());
        entity.setSurname(customer.surname());
        entity.setName(customer.name());
        entity.setPatronymic(customer.patronymic());
        entity.setPhone(customer.phone());
        entity.setEmail(customer.email());
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (OptimisticLockingFailureException e) {
            throw new StaleDataException("customer", customer.id());
        }
    }

    private static Customer toDomain(CustomerEntity entity) {
        return new Customer(
                new CustomerId(entity.getId()),
                entity.getSurname(),
                entity.getName(),
                entity.getPatronymic(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getVersion());
    }
}
