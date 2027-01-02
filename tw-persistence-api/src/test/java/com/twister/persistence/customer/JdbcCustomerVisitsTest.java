package com.twister.persistence.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.Money;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.customer.CustomerVisits;
import com.twister.workflow.customer.Visits;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.order.OrderRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Visits counted from orders saved by the real order adapter. Without a test transaction, so reads go to the file. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcCustomerVisitsTest {

    private static final UserId BY = UserId.newId();
    private static final Instant MONDAY = Instant.parse("2026-11-30T09:00:00Z");

    @Autowired
    private CustomerVisits visits;

    @Autowired
    private CustomerDao customers;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void storeTheStaffMember() {
        SqliteTables.clear(dataSource);
        new JdbcTemplate(dataSource)
                .update(
                        "INSERT INTO user_accounts (id, display_name, pin_hash, active, version)"
                                + " VALUES (?, 'Oleg', 'x', 1, 1)",
                        BY.value().toString());
    }

    @Test
    void countsTheOrdersAndTakesTheLastAcceptanceOrHandover() {
        CustomerId anna = customer("Petrova");
        CustomerId maria = customer("Orlova");
        CustomerId oleg = customer("Smirnov");
        RepairOrder handedOver = accepted(anna, MONDAY);
        handedOver.startDiagnosis(BY, MONDAY.plusSeconds(60));
        handedOver.recordDiagnosis(0, "Nothing wrong", new Money(0), BY, MONDAY.plusSeconds(90));
        handedOver.closeWithoutRepair(BY, MONDAY.plusSeconds(120));
        handedOver.handOver(handedOver.version(), null, "Pays later", BY, MONDAY.plusSeconds(3_600));
        orders.save(handedOver);
        RepairOrder cancelled = accepted(anna, MONDAY.plusSeconds(1_800));
        // A cancellation is no visit: the customer need not come for it.
        cancelled.cancel(cancelled.version(), "Changed their mind", BY, MONDAY.plusSeconds(7_200));
        orders.save(cancelled);
        orders.save(accepted(oleg, MONDAY));

        Map<CustomerId, Visits> found = visits.forCustomers(List.of(anna, maria));

        assertThat(found).containsExactly(Map.entry(anna, new Visits(2, MONDAY.plusSeconds(3_600))));
    }

    @Test
    void noCustomersHaveNoVisits() {
        assertThat(visits.forCustomers(List.of())).isEmpty();
    }

    private CustomerId customer(String surname) {
        return customers
                .save(new Customer(CustomerId.newId(), surname, "Anna", null, null, null))
                .id();
    }

    private RepairOrder accepted(CustomerId customer, Instant at) {
        LocalDate day = LocalDate.ofInstant(at, ZoneOffset.UTC);
        RepairOrder order = RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                customer,
                new SubjectId(UUID.randomUUID()),
                "Flat tyre",
                IntakeNotes.NONE,
                day.plusDays(2),
                day,
                BY,
                at);
        orders.save(order);
        // Later changes are saved over the stored version.
        return orders.get(order.id());
    }
}
