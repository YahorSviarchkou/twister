package com.twister.desktop.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.UpdateCustomer;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.vehicle.ServiceRecord;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomersViewModelTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private final CustomersViewModel model = new CustomersViewModel(
            workflow.find,
            workflow.show,
            workflow.customerOrders,
            workflow.serviceBook,
            workflow.orders.access,
            workflow.orders.session,
            new DirectBackground());
    private final List<String> intakes = new ArrayList<>();

    private CustomerId anna;
    private VehicleId bike;
    private VehicleId scooter;

    @BeforeEach
    void annaHasTwoVehiclesAndOrders() {
        workflow.orders.session.switchTo(SwitchableActor.FRONT_DESK);
        anna = workflow.customer("Petrova", "Anna", "+375291234567");
        bike = workflow.vehicle(anna, "Merida Big.Nine");
        scooter = workflow.vehicle(anna, "Xiaomi 4 Pro");
        workflow.customer("Orlova", "Maria", "+375447778899");
    }

    @Test
    void pickingACustomerShowsTheirVehiclesOrdersAndTheFirstVehiclesBook() {
        OrderId bikeOrder = workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.clock.advance(Duration.ofDays(1));
        OrderId scooterOrder = workflow.order(anna, scooter, "Flat tyre");
        workflow.orders.cancel.handle(new CancelOrder(scooterOrder, "Fixed it himself"));
        model.shown();

        model.search("petrova");
        model.selectedProperty().set(model.customers().getFirst());

        assertThat(model.customers()).extracting(CustomerMatch::fullName).containsExactly("Petrova Anna");
        assertThat(model.vehicles()).extracting(OwnedVehicle::id).containsExactlyInAnyOrder(bike, scooter);
        assertThat(model.orders())
                .extracting(BoardRow::id, BoardRow::subjectName)
                .containsExactly(tuple(scooterOrder, "Xiaomi 4 Pro"), tuple(bikeOrder, "Merida Big.Nine"));
        OwnedVehicle first = model.selectedVehicleProperty().get();
        assertThat(first).isEqualTo(model.vehicles().getFirst());
        assertThat(model.serviceBook())
                .extracting(ServiceRecord::order)
                .containsExactly(first.id().equals(bike) ? bikeOrder : scooterOrder);

        model.selectedVehicleProperty().set(vehicle(first.id().equals(bike) ? scooter : bike));

        assertThat(model.serviceBook())
                .extracting(ServiceRecord::order)
                .containsExactly(first.id().equals(bike) ? scooterOrder : bikeOrder);
    }

    @Test
    void totalLeavesCancelledOrdersOut() {
        workflow.orders.session.switchTo(SwitchableActor.OWNER);
        OrderId estimated = workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.startDiagnosis.handle(new StartDiagnosis(estimated));
        workflow.orders.recordDiagnosis.handle(new RecordDiagnosis(estimated, "Worn pads", Money.ZERO));
        workflow.orders.addItem(estimated, 2_500);
        OrderId cancelled = workflow.order(anna, bike, "Gears skip");
        workflow.orders.startDiagnosis.handle(new StartDiagnosis(cancelled));
        workflow.orders.recordDiagnosis.handle(new RecordDiagnosis(cancelled, "Worn cable", Money.ZERO));
        workflow.orders.addItem(cancelled, 900);
        workflow.orders.cancel.handle(new CancelOrder(cancelled, "Too expensive"));

        pickAnna();

        assertThat(model.ordersTotalProperty().get()).isEqualTo(new Money(2_500));

        model.selectedProperty().set(null);

        assertThat(model.orders()).isEmpty();
        assertThat(model.ordersTotalProperty().get()).isNull();
        assertThat(model.vehicles()).isEmpty();
        assertThat(model.serviceBook()).isEmpty();
    }

    @Test
    void searchKeepsTheCustomerPickedWhileItFindsThem() {
        pickAnna();

        model.search("+375 29");

        assertThat(model.selectedProperty().get().id()).isEqualTo(anna);

        model.search("Orlova");

        assertThat(model.customers()).extracting(CustomerMatch::fullName).containsExactly("Orlova Maria");
        assertThat(model.selectedProperty().get()).isNull();

        model.search("  ");

        assertThat(model.customers()).isEmpty();
    }

    @Test
    void newCustomerComesFirstAndIsPicked() {
        model.search("Petrova");
        CustomerId ivan = workflow.customer("Ivanov", "Ivan", null);

        model.customerSaved(ivan);

        assertThat(model.doneKeyProperty().get()).isEqualTo("customers.saved");
        assertThat(model.customers()).extracting(CustomerMatch::id).containsExactly(ivan, anna);
        assertThat(model.selectedProperty().get().id()).isEqualTo(ivan);
        assertThat(model.vehicles()).isEmpty();
        assertThat(model.selectedVehicleProperty().get()).isNull();
    }

    @Test
    void changedCustomerIsShownInPlaceWithTheSameVehiclePicked() {
        pickAnna();
        model.selectedVehicleProperty().set(vehicle(scooter));
        workflow.update.handle(new UpdateCustomer(anna, "Petrova", "Anna", "Sergeevna", "+375291234567", null));

        model.customerSaved(anna);

        assertThat(model.customers()).hasSize(1);
        assertThat(model.selectedProperty().get().fullName()).isEqualTo("Petrova Anna Sergeevna");
        assertThat(model.selectedVehicleProperty().get().id()).isEqualTo(scooter);
    }

    @Test
    void addedVehicleIsPicked() {
        pickAnna();
        VehicleId kick = workflow.vehicle(anna, "Micro Speed");

        model.vehicleAdded(kick);

        assertThat(model.doneKeyProperty().get()).isEqualTo("customers.vehicle.added");
        assertThat(model.vehicles()).hasSize(3);
        assertThat(model.selectedVehicleProperty().get().id()).isEqualTo(kick);
        assertThat(model.serviceBook()).isEmpty();
    }

    @Test
    void cardReadsItsOrdersAgainWhenOrdersChangeAndWhenShownAgain() {
        model.shown();
        pickAnna();
        OrderId first = workflow.order(anna, bike, "Brakes squeal");

        model.ordersChanged(Set.of(first));

        assertThat(model.orders()).extracting(BoardRow::id).containsExactly(first);

        OrderId second = workflow.order(anna, bike, "Gears skip");
        model.shown();

        assertThat(model.orders()).extracting(BoardRow::id).containsExactly(second, first);
    }

    @Test
    void frontDeskStartsAnOrderForTheCustomerAndVehiclePicked() {
        model.setIntakeStarter((customer, vehicle) -> intakes.add(customer + " " + vehicle));
        model.shown();
        model.search("Petrova");

        model.startOrder();

        assertThat(intakes).isEmpty();

        model.selectedProperty().set(model.customers().getFirst());
        model.selectedVehicleProperty().set(vehicle(scooter));
        model.startOrder();
        model.selectedVehicleProperty().set(null);
        model.startOrder();

        assertThat(model.mayManageProperty().get()).isTrue();
        assertThat(model.mayStartOrderProperty().get()).isTrue();
        assertThat(intakes).containsExactly(anna + " " + scooter, anna + " null");
    }

    @Test
    void mechanicOnlyLooks() {
        model.setIntakeStarter((customer, vehicle) -> intakes.add(customer.toString()));
        workflow.orders.session.switchTo(SwitchableActor.MECHANIC);
        model.shown();
        pickAnna();

        model.startOrder();

        assertThat(model.mayManageProperty().get()).isFalse();
        assertThat(model.mayStartOrderProperty().get()).isFalse();
        assertThat(intakes).isEmpty();
        assertThat(model.vehicles()).hasSize(2);
    }

    @Test
    void withoutAnIntakeNobodyStartsOrdersHere() {
        model.shown();

        assertThat(model.mayStartOrderProperty().get()).isFalse();
    }

    @Test
    void ordersOpenThroughTheOpener() {
        List<OrderId> opened = new ArrayList<>();
        model.setOpener(opened::add);
        OrderId order = workflow.order(anna, bike, "Brakes squeal");

        model.openOrder(order);
        model.openOrder(null);

        assertThat(opened).containsExactly(order);
    }

    @Test
    void unknownCustomerIsReported() {
        model.customerSaved(CustomerId.newId());

        assertThat(model.errorKeyProperty().get()).isEqualTo("customer.notFound");
    }

    private void pickAnna() {
        model.search("Petrova");
        model.selectedProperty().set(model.customers().getFirst());
    }

    private OwnedVehicle vehicle(VehicleId id) {
        return model.vehicles().stream()
                .filter(vehicle -> vehicle.id().equals(id))
                .findFirst()
                .orElseThrow();
    }
}
