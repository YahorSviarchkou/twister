package com.twister.persistence.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.order.BoardFilter;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.OrderQueriesContract;
import com.twister.workflow.order.OrderRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The SQL of the board and the card agrees with the aggregate's rules the in-memory fake applies. Without a test
 * transaction, so every read goes to the file.
 */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcOrderQueriesTest extends OrderQueriesContract {

    private static final String AT = "2026-11-01T10:00:00.000000000Z";
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);

    @Autowired
    private OrderQueries queries;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private CustomerDao customers;

    @Autowired
    private DataSource dataSource;

    /** SQLite folds ASCII letters only, so the fake, which folds in Java, could not catch this. */
    @Test
    void cyrillicNamesAreFoundInAnyCaseWithYoAsYe() {
        accept(customer("Петрова", "Анна", "Сергеевна"));
        accept(customer("Королёв", "Пётр", null));
        accept(customer("Королев_а", "Олег", null));

        assertThat(sequences("петрова")).containsExactly(1);
        assertThat(sequences("ПЕТРОВА анна")).containsExactly(1);
        assertThat(sequences("СЕРГЕЕВНА")).containsExactly(1);
        assertThat(sequences("королев")).containsExactly(2, 3);
        assertThat(sequences("КОРОЛЁВ петр")).containsExactly(2);
        assertThat(sequences("в_а")).containsExactly(3);
        assertThat(sequences("%")).isEmpty();
    }

    @Override
    protected void start() {
        SqliteTables.clear(dataSource);
    }

    @Override
    protected OrderRepository orders() {
        return orders;
    }

    @Override
    protected OrderQueries queries() {
        return queries;
    }

    @Override
    protected void storeUser(UserId id, String displayName) {
        new JdbcTemplate(dataSource)
                .update(
                        "INSERT INTO user_accounts (id, display_name, pin_hash, active, version) VALUES (?, ?, 'x', 1, 1)",
                        id.value().toString(),
                        displayName);
    }

    @Override
    protected void storeCustomer(Customer customer) {
        customers.save(customer);
    }

    @Override
    protected void storeServiceType(long id, String name) {
        new JdbcTemplate(dataSource)
                .update(
                        "INSERT INTO service_types (id, name, created_at, created_by) VALUES (?, ?, ?, 'SYSTEM')",
                        id,
                        name,
                        AT);
    }

    private Customer customer(String surname, String name, String patronymic) {
        Customer customer = new Customer(CustomerId.newId(), surname, name, patronymic, null, null);
        storeCustomer(customer);
        return customer;
    }

    private void accept(Customer customer) {
        orders.save(RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                customer.id(),
                new SubjectId(UUID.randomUUID()),
                "Squeaky brakes",
                TODAY,
                TODAY,
                FRONT_DESK,
                Instant.parse(AT)));
    }

    private List<Integer> sequences(String words) {
        return queries.board(new BoardFilter(Set.of(), words, null, null, null, TODAY, 10, 0)).rows().stream()
                .map(row -> row.number().sequence())
                .sorted()
                .toList();
    }

    @Override
    protected void storeSpare(long id, String name) {
        new JdbcTemplate(dataSource)
                .update(
                        "INSERT INTO spares (id, name, created_at, created_by) VALUES (?, ?, ?, 'SYSTEM')",
                        id,
                        name,
                        AT);
    }
}
