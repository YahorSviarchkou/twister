package com.twister.persistence.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.specification.CustomerSpecification;
import com.twister.workflow.dao.CustomerDao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CustomerDao} on the {@code customers} table. A save copies the customer into the stored row, so its audit
 * fields and version stay, and flushes at once: an order saved with plain JDBC in the same transaction must see the
 * row for its foreign key.
 */
public class JpaCustomerDao implements CustomerDao {

    private static final Sort BY_NAME = Sort.by("surname", "name", "patronymic");

    private final CustomerRepository repository;

    public JpaCustomerDao(CustomerRepository repository) {
        this.repository = repository;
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
    @Transactional
    public Customer save(Customer customer) {
        CustomerEntity entity = repository
                .findById(customer.id().value())
                .orElseGet(
                        () -> CustomerEntity.builder().id(customer.id().value()).build());
        entity.setSurname(customer.surname());
        entity.setName(customer.name());
        entity.setPatronymic(customer.patronymic());
        entity.setPhone(customer.phone());
        entity.setEmail(customer.email());
        return toDomain(repository.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public void deleteById(CustomerId customerId) {
        repository.deleteById(customerId.value());
    }

    private static Customer toDomain(CustomerEntity entity) {
        return new Customer(
                new CustomerId(entity.getId()),
                entity.getSurname(),
                entity.getName(),
                entity.getPatronymic(),
                entity.getPhone(),
                entity.getEmail());
    }
}
