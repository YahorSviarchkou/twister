package com.twister.persistence.order;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.OrderQueriesContract;
import com.twister.workflow.order.OrderRepository;
import javax.sql.DataSource;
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

    @Autowired
    private OrderQueries queries;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private CustomerDao customers;

    @Autowired
    private DataSource dataSource;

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
                        "INSERT INTO service_types (id, name, created_at, created_by) VALUES (?, ?, ?, 'SYSTEM')"
                                + " ON CONFLICT (id) DO UPDATE SET name = excluded.name",
                        id,
                        name,
                        AT);
    }

    @Override
    protected void storeSpare(long id, String name) {
        new JdbcTemplate(dataSource)
                .update(
                        "INSERT INTO spares (id, name, created_at, created_by) VALUES (?, ?, ?, 'SYSTEM')"
                                + " ON CONFLICT (id) DO UPDATE SET name = excluded.name",
                        id,
                        name,
                        AT);
    }
}
