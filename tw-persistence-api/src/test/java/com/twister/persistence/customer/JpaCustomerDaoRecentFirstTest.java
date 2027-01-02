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
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.order.OrderRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The most recent customers first, by the visits of orders saved by the real order adapter or by registration. Without
 * a test transaction, so reads go to the file.
 */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaCustomerDaoRecentFirstTest {

    private static final UserId BY = UserId.newId();
    private static final Instant MONDAY = Instant.parse("2026-11-30T09:00:00Z");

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
    void lastVisitOrElseRegistrationPutsTheMostRecentFirst() {
        CustomerId handedOver = customer(UUID.randomUUID(), at(0));
        RepairOrder bike = accepted(handedOver, at(2));
        bike.startDiagnosis(BY, at(2).plusSeconds(60));
        bike.recordDiagnosis(0, "Nothing wrong", new Money(0), BY, at(2).plusSeconds(90));
        bike.closeWithoutRepair(BY, at(2).plusSeconds(120));
        bike.handOver(bike.version(), null, "Pays later", BY, at(6));
        orders.save(bike);
        CustomerId broughtIn = customer(UUID.randomUUID(), at(1));
        accepted(broughtIn, at(5));
        CustomerId registered = customer(UUID.randomUUID(), at(4));
        CustomerId cancelled = customer(UUID.randomUUID(), at(1));
        RepairOrder scooter = accepted(cancelled, at(3));
        // A cancellation is no visit, as for the visits on the customer card.
        scooter.cancel(scooter.version(), "Changed their mind", BY, at(7));
        orders.save(scooter);

        assertThat(ids(customers.findRecentFirst(0, 10))).containsExactly(handedOver, broughtIn, registered, cancelled);
    }

    @Test
    void tieGoesToTheGreaterId() {
        CustomerId lower = customer(UUID.fromString("00000000-0000-4000-8000-000000000001"), at(1));
        CustomerId greater = customer(UUID.fromString("f0000000-0000-4000-8000-000000000001"), at(0));
        accepted(greater, at(1));

        assertThat(ids(customers.findRecentFirst(0, 10))).containsExactly(greater, lower);
    }

    @Test
    void pagesSkipTheOffsetAndStopAtTheLimit() {
        CustomerId oldest = customer(UUID.randomUUID(), at(0));
        CustomerId middle = customer(UUID.randomUUID(), at(1));
        CustomerId newest = customer(UUID.randomUUID(), at(2));

        assertThat(ids(customers.findRecentFirst(0, 2))).containsExactly(newest, middle);
        assertThat(ids(customers.findRecentFirst(2, 2))).containsExactly(oldest);
        assertThat(customers.findRecentFirst(3, 2)).isEmpty();
        assertThat(customers.count()).isEqualTo(3);
    }

    @Test
    void customerIsReadWithAllDetails() {
        var anna = new Customer(CustomerId.newId(), "Petrova", "Anna", null, "+375291234567", "anna@example.com");
        customers.save(anna);

        assertThat(customers.findRecentFirst(0, 1)).containsExactly(anna);
    }

    private static Instant at(int days) {
        return MONDAY.plus(Duration.ofDays(days));
    }

    // Registered at the given instant: auditing takes the system clock, so the test sets the column itself.
    private CustomerId customer(UUID id, Instant registered) {
        CustomerId customer = customers
                .save(new Customer(new CustomerId(id), "Petrova", "Anna", null, null, null))
                .id();
        new JdbcTemplate(dataSource)
                .update(
                        "UPDATE customers SET created_at = ? WHERE id = ?",
                        StoredInstants.format(registered),
                        id.toString());
        return customer;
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

    private static List<CustomerId> ids(List<Customer> found) {
        return found.stream().map(Customer::id).toList();
    }
}
