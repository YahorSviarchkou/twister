package com.twister.persistence.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.DomainException;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.order.OrderRepositoryContract;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storage adapter keeps the contract the scenarios rely on. Without a test transaction, so every read goes to the
 * file; Spring would not apply one to the inherited test methods anyway.
 */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcOrderRepositoryTest extends OrderRepositoryContract {

    private static final String AT = "2026-12-05T10:00:00.000000000Z";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    @Autowired
    private OrderRepository orders;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    @BeforeEach
    void storeTheRowsOrdersPointTo() {
        SqliteTables.clear(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update(
                "INSERT INTO customers (id, surname, name, patronymic, created_at, created_by, version)"
                        + " VALUES (?, 'Petrova', 'Anna', 'Sergeevna', ?, 'SYSTEM', 0)",
                CUSTOMER.value().toString(),
                AT);
        jdbc.update(
                "INSERT INTO user_accounts (id, display_name, pin_hash, active, version) VALUES (?, 'Oleg', 'x', 1, 1)",
                BY.value().toString());
        for (long serviceType : new long[] {SERVICE_TYPE, OTHER_SERVICE_TYPE}) {
            jdbc.update(
                    "INSERT INTO service_types (id, name, created_at, created_by) VALUES (?, ?, ?, 'SYSTEM')",
                    serviceType,
                    "SERVICE " + serviceType,
                    AT);
        }
        jdbc.update(
                "INSERT INTO spares (id, name, created_at, created_by) VALUES (?, 'BRAKE PADS', ?, 'SYSTEM')",
                SPARE,
                AT);
    }

    @Override
    protected OrderRepository repository() {
        return orders;
    }

    @Test
    void orderOfAnUnknownCustomerIsRejected() {
        RepairOrder order = RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                CustomerId.newId(),
                new SubjectId(CUSTOMER.value()),
                "Flat tyre",
                TODAY,
                TODAY,
                BY,
                Instant.parse(AT));

        assertThatThrownBy(() -> orders.save(order)).isInstanceOf(DataAccessException.class);
        assertThat(orders.find(order.id())).isEmpty();
    }

    @Test
    void unknownStatusIsRejectedByTheTable() {
        RepairOrder order = savedOrder();

        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE repair_orders SET status = 'LOST' WHERE id = ?",
                        order.id().value().toString()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void dueDateIsStoredAsIsoText() {
        RepairOrder order = savedOrder();

        assertThat(jdbc.queryForObject(
                        "SELECT due_date FROM repair_orders WHERE id = ?",
                        String.class,
                        order.id().value().toString()))
                .isEqualTo("2026-12-09");
    }

    @Test
    void malformedDueDateIsRejectedByTheTable() {
        RepairOrder order = savedOrder();

        for (String malformed : new String[] {"2026-12-9", "09.12.2026", "2026-02-30", "2026-12-09T00:00"}) {
            assertThatThrownBy(() -> jdbc.update(
                            "UPDATE repair_orders SET due_date = ? WHERE id = ?",
                            malformed,
                            order.id().value().toString()))
                    .as(malformed)
                    .isInstanceOf(DataAccessException.class);
        }
    }

    @Test
    void orderLeftWithThePlaceholderDueDateFailsOnLoading() {
        RepairOrder order = savedOrder();
        jdbc.update(
                "UPDATE repair_orders SET due_date = '0001-01-01' WHERE id = ?",
                order.id().value().toString());

        assertThatThrownBy(() -> orders.find(order.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.restore.invalid"));
    }

    @Test
    void damagedHistoryFailsOnLoading() {
        RepairOrder order = savedOrder();
        jdbc.update(
                "UPDATE order_status_changes SET to_status = 'READY' WHERE order_id = ? AND position = 0",
                order.id().value().toString());

        assertThatThrownBy(() -> orders.find(order.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("history.broken"));
    }

    private RepairOrder savedOrder() {
        RepairOrder order = RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                CUSTOMER,
                new SubjectId(CUSTOMER.value()),
                "Flat tyre",
                TODAY.plusDays(4),
                TODAY,
                BY,
                Instant.parse(AT));
        orders.save(order);
        return order;
    }
}
