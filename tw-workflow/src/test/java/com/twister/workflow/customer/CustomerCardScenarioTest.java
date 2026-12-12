package com.twister.workflow.customer;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The customer card shows one customer as the search does, read again after each change at the desk. */
class CustomerCardScenarioTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();

    @Test
    void cardFollowsTheChangesOfTheCustomerTheirVehiclesAndVisits() {
        workflow.orders.session.switchTo(FRONT_DESK);
        CustomerId anna = workflow.customer("Petrova", "Anna", "+375 29 123-45-67");

        CustomerMatch fresh = workflow.show.handle(new ShowCustomer(anna));

        assertThat(fresh.fullName()).isEqualTo("Petrova Anna");
        assertThat(fresh.phone()).isEqualTo("+375291234567");
        assertThat(fresh.vehicles()).isEmpty();
        assertThat(fresh.orderCount()).isZero();
        assertThat(fresh.lastVisit()).isNull();

        workflow.update.handle(new UpdateCustomer(anna, "Petrova", "Anna", "Sergeevna", "+375291234567", "a@b.by"));
        VehicleId bike = workflow.vehicle(anna, "Merida Big.Nine");
        workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.clock.advance(Duration.ofDays(3));
        var second = workflow.order(anna, bike, "Gears skip");
        workflow.orders.cancel.handle(new CancelOrder(second, OrderStatus.ACCEPTED, "Changed their mind"));

        CustomerMatch changed = workflow.show.handle(new ShowCustomer(anna));

        assertThat(changed.fullName()).isEqualTo("Petrova Anna Sergeevna");
        assertThat(changed.email()).isEqualTo("a@b.by");
        assertThat(changed.vehicles()).extracting(OwnedVehicle::id).containsExactly(bike);
        assertThat(changed.orderCount()).isEqualTo(2);
        assertThat(changed.lastVisit()).isEqualTo(TestWorkflow.NOW.plus(Duration.ofDays(3)));
    }

    @Test
    void handoverCountsAsAVisit() {
        CustomerId anna = workflow.customer("Petrova", "Anna", null);
        VehicleId bike = workflow.vehicle(anna, "Merida Big.Nine");
        var order = workflow.order(anna, bike, "Nothing works");
        workflow.orders.startDiagnosis.handle(new StartDiagnosis(order));
        workflow.orders.recordDiagnosis.handle(new RecordDiagnosis(order, "Fine", Money.ZERO));
        workflow.orders.closeWithoutRepair.handle(new CloseWithoutRepair(order));
        workflow.orders.clock.advance(Duration.ofDays(1));
        workflow.orders.handOver.handle(new HandOverOrder(order));

        assertThat(workflow.show.handle(new ShowCustomer(anna)).lastVisit())
                .isEqualTo(TestWorkflow.NOW.plus(Duration.ofDays(1)));
    }

    @Test
    void mechanicSeesTheCard() {
        CustomerId anna = workflow.customer("Petrova", "Anna", null);
        workflow.orders.session.switchTo(MECHANIC);

        assertThat(workflow.show.handle(new ShowCustomer(anna)).id()).isEqualTo(anna);
    }

    @Test
    void unknownCustomerHasNoCard() {
        assertThatThrownBy(() -> workflow.show.handle(new ShowCustomer(CustomerId.newId())))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("customer.notFound"));
    }
}
