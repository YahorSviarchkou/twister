package com.twister.workflow.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A customer's vehicle is registered and taken in for repair, through the real use cases and the subject lookup. */
class VehicleIntakeScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private final InMemoryVehicleDao vehicles = new InMemoryVehicleDao();
    private final InMemoryVehicleTypes types = new InMemoryVehicleTypes();
    private final InMemoryReferenceDao<VehicleBrand> brands = new InMemoryReferenceDao<>();
    private final RegisterVehicleHandler register =
            new RegisterVehicleHandler(vehicles, workflow.customers, types, brands, workflow.session, workflow.access);
    private final AcceptOrderHandler accept = new AcceptOrderHandler(
            workflow.orders,
            workflow.customers,
            new VehicleSubjects(vehicles),
            workflow.events,
            workflow.session,
            workflow.clock,
            workflow.access);

    @Test
    void registeredVehicleIsTakenInForRepair() {
        CustomerId owner = workflow.customers.register("Ivanova");
        VehicleId id = register.handle(new RegisterVehicle(
                owner, "Blue Cube", "Scratched frame", "Aim", 2022, InMemoryVehicleTypes.BIKE, null, null, null));
        OrderId order = accept.handle(
                        new AcceptOrder(owner, id.asSubject(), "Brakes squeal", IntakeNotes.NONE, TestWorkflow.DUE))
                .id();

        Vehicle vehicle = vehicles.findById(id).orElseThrow();
        assertThat(vehicle.owner()).isEqualTo(owner);
        assertThat(vehicle.type().getName()).isEqualTo("BIKE");
        assertThat(vehicle.brand()).isNull();
        assertThat(vehicles.find(VehicleFilter.ownedBy(owner))).containsExactly(vehicle);
        RepairOrder stored = workflow.stored(order);
        assertThat(stored.subjectId()).isEqualTo(id.asSubject());
        assertThat(stored.customerId()).isEqualTo(owner);
    }

    @Test
    void vehicleOfAnUnknownCustomerIsNotRegistered() {
        var command = registration(CustomerId.newId(), "Blue Cube");

        assertThatThrownBy(() -> register.handle(command))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("customer.notFound"));
        assertThat(vehicles.count()).isZero();
    }

    @Test
    void vehicleNeedsAName() {
        CustomerId owner = workflow.customers.register("Ivanova");

        assertThatThrownBy(() -> register.handle(registration(owner, " ")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("vehicle.name.missing"));
        assertThatThrownBy(() -> register.handle(registration(owner, null)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("vehicle.name.missing"));
        assertThat(vehicles.count()).isZero();
    }

    @Test
    void vehiclesMayHaveTheSameName() {
        CustomerId owner = workflow.customers.register("Ivanova");
        register.handle(registration(owner, "Blue Cube"));

        register.handle(registration(workflow.customers.register("Smirnov"), "Blue Cube"));
        register.handle(registration(owner, "Blue Cube"));

        assertThat(vehicles.count()).isEqualTo(3);
        assertThat(vehicles.find(VehicleFilter.ownedBy(owner))).hasSize(2);
    }

    @Test
    void serialNumberAndColourAreKeptAndATextThatIsTooLongIsRefused() {
        CustomerId owner = workflow.customers.register("Ivanova");

        VehicleId id = register.handle(
                new RegisterVehicle(owner, "Blue Cube", null, null, null, null, null, " WTU 123-A ", " blue "));

        Vehicle vehicle = vehicles.findById(id).orElseThrow();
        assertThat(vehicle.serialNumber()).isEqualTo("WTU 123-A");
        assertThat(vehicle.colour()).isEqualTo("blue");
        assertThatThrownBy(() -> register.handle(registration(owner, "n".repeat(121))))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("vehicle.name.tooLong"));
        assertThat(vehicles.count()).isOne();
    }

    @Test
    void typeAndBrandMustBeStored() {
        CustomerId owner = workflow.customers.register("Ivanova");

        assertThatThrownBy(() -> register.handle(
                        new RegisterVehicle(owner, "Blue Cube", null, null, null, 99L, null, null, null)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("vehicleType.notFound"));
        assertThatThrownBy(() -> register.handle(new RegisterVehicle(
                        owner, "Blue Cube", null, null, null, InMemoryVehicleTypes.BIKE, 99L, null, null)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("vehicleBrand.notFound"));
        assertThat(vehicles.count()).isZero();
    }

    @Test
    void unregisteredVehicleIsNotTakenIn() {
        CustomerId owner = workflow.customers.register("Ivanova");

        assertThatThrownBy(() -> accept.handle(new AcceptOrder(
                        owner, VehicleId.newId().asSubject(), "Flat tyre", IntakeNotes.NONE, TestWorkflow.DUE)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("subject.notFound"));
        assertThat(workflow.events.published()).isEmpty();
    }

    @Test
    void vehicleOfAnotherCustomerIsNotTakenInAndUsesNoOrderNumber() {
        CustomerId ivanova = workflow.customers.register("Ivanova");
        CustomerId smirnov = workflow.customers.register("Smirnov");
        SubjectId cube = register.handle(registration(ivanova, "Blue Cube")).asSubject();

        assertThatThrownBy(() ->
                        accept.handle(new AcceptOrder(smirnov, cube, "Flat tyre", IntakeNotes.NONE, TestWorkflow.DUE)))
                .isInstanceOf(DomainException.class)
                .satisfies(
                        e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.subject.otherCustomer"));
        assertThat(workflow.events.published()).isEmpty();

        var accepted = accept.handle(new AcceptOrder(ivanova, cube, "Flat tyre", IntakeNotes.NONE, TestWorkflow.DUE));
        assertThat(accepted.number().sequence()).isOne();
    }

    @Test
    void vehicleOfAnUnknownCustomerIsNotTakenIn() {
        VehicleId id = register.handle(registration(workflow.customers.register("Ivanova"), "Blue Cube"));

        assertThatThrownBy(() -> accept.handle(new AcceptOrder(
                        CustomerId.newId(), id.asSubject(), "Flat tyre", IntakeNotes.NONE, TestWorkflow.DUE)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("customer.notFound"));
        assertThat(workflow.events.published()).isEmpty();
    }

    @Test
    void subjectsAreNamedByTheirVehicles() {
        CustomerId owner = workflow.customers.register("Ivanova");
        SubjectId cube = register.handle(registration(owner, "Blue Cube")).asSubject();
        SubjectId kugoo = register.handle(registration(owner, "Red Kugoo")).asSubject();
        SubjectId unknown = VehicleId.newId().asSubject();

        assertThat(new VehicleSubjects(vehicles).namesOf(List.of(cube, kugoo, unknown)))
                .isEqualTo(Map.of(cube, "Blue Cube", kugoo, "Red Kugoo"));
    }

    private static RegisterVehicle registration(CustomerId owner, String name) {
        return new RegisterVehicle(owner, name, null, null, null, null, null, null, null);
    }
}
