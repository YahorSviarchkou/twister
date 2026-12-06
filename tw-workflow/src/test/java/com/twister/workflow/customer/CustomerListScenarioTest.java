package com.twister.workflow.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Without a search, staff look through every customer a page at a time, the most recent first. */
class CustomerListScenarioTest {

    private final CustomerTestWorkflow workflow = new CustomerTestWorkflow();

    @Test
    void lastVisitOrElseRegistrationPutsTheMostRecentFirst() {
        CustomerId anna = registerAndWait("Petrova");
        CustomerId maria = registerAndWait("Orlova");
        CustomerId oleg = registerAndWait("Smirnov");
        workflow.visits.record(anna, new Visits(2, workflow.clock.instant()));
        workflow.clock.advance(Duration.ofMinutes(1));
        CustomerId ivan = registerAndWait("Ivanov");
        workflow.visits.record(maria, new Visits(1, Instant.parse("2020-01-01T00:00:00Z")));

        CustomerPage page = workflow.list.handle(new ListCustomers(0, 10));

        assertThat(page.customers()).extracting(CustomerMatch::id).containsExactly(ivan, anna, oleg, maria);
        assertThat(page.offset()).isZero();
        assertThat(page.total()).isEqualTo(4);
        CustomerMatch withVisits = page.customers().get(1);
        assertThat(withVisits.orderCount()).isEqualTo(2);
        assertThat(withVisits.lastVisit()).isNotNull();
    }

    @Test
    void pagesFollowEachOtherAndCountEveryCustomer() {
        CustomerId first = registerAndWait("Petrova");
        CustomerId second = registerAndWait("Orlova");
        CustomerId third = registerAndWait("Smirnov");

        CustomerPage top = workflow.list.handle(new ListCustomers(0, 2));
        CustomerPage rest = workflow.list.handle(new ListCustomers(2, 2));

        assertThat(top.customers()).extracting(CustomerMatch::id).containsExactly(third, second);
        assertThat(rest.customers()).extracting(CustomerMatch::id).containsExactly(first);
        assertThat(rest.offset()).isEqualTo(2);
        assertThat(rest.total()).isEqualTo(3);
    }

    @Test
    void offsetPastTheEndGivesTheLastPage() {
        CustomerId oldest = registerAndWait("Petrova");
        registerAndWait("Orlova");
        registerAndWait("Smirnov");

        CustomerPage page = workflow.list.handle(new ListCustomers(10, 2));

        assertThat(page.offset()).isEqualTo(2);
        assertThat(page.customers()).extracting(CustomerMatch::id).containsExactly(oldest);
        assertThat(page.total()).isEqualTo(3);
    }

    @Test
    void withoutCustomersThePageIsEmpty() {
        CustomerPage page = workflow.list.handle(new ListCustomers(50, 50));

        assertThat(page.customers()).isEmpty();
        assertThat(page.offset()).isZero();
        assertThat(page.total()).isZero();
    }

    @Test
    void negativeOffsetOrEmptyPageIsRefused() {
        assertThatThrownBy(() -> new ListCustomers(-1, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ListCustomers(0, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anOrderBringsTheCustomerToTheTop() {
        var card = new CustomerCardTestWorkflow();
        CustomerId anna = card.customer("Petrova", "Anna", null);
        VehicleId bike = card.vehicle(anna, "Merida Big.Nine");
        card.orders.clock.advance(Duration.ofMinutes(1));
        CustomerId maria = card.customer("Orlova", "Maria", null);
        card.orders.clock.advance(Duration.ofMinutes(1));

        assertThat(ids(card.list.handle(new ListCustomers(0, 10)))).containsExactly(maria, anna);

        card.order(anna, bike, "Brakes squeal");

        assertThat(ids(card.list.handle(new ListCustomers(0, 10)))).containsExactly(anna, maria);
    }

    private CustomerId registerAndWait(String surname) {
        CustomerId id = workflow.register.handle(new RegisterCustomer(surname, "Anna", null, null, null));
        workflow.clock.advance(Duration.ofMinutes(1));
        return id;
    }

    private static List<CustomerId> ids(CustomerPage page) {
        return page.customers().stream().map(CustomerMatch::id).toList();
    }
}
