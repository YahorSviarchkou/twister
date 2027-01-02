package com.twister.workflow.customer;

import static com.twister.workflow.customer.CustomerTestWorkflow.FRONT_DESK;
import static com.twister.workflow.customer.CustomerTestWorkflow.MECHANIC;
import static com.twister.workflow.customer.CustomerTestWorkflow.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.ChangeVehicle;
import com.twister.workflow.vehicle.ListVehicleChoices;
import com.twister.workflow.vehicle.RegisterVehicle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The customer use cases and vehicle registration against every role (tw-docs/adr/0010): everybody may look customers
 * up and see the vehicle types and brands, only the owner and the front desk may change them or add a brand. A denied
 * change stores nothing. The order use cases have
 * their own matrix in {@code PermissionMatrixTest}.
 */
class CustomerPermissionMatrixTest {

    /** Tries the use case on a customer the owner registered. */
    enum UseCase {
        FIND((workflow, anna) -> workflow.find.handle(new FindCustomers("Petrova", 10))),
        LIST((workflow, anna) -> workflow.list.handle(new ListCustomers(0, 10))),
        REGISTER((workflow, anna) ->
                workflow.register.handle(new RegisterCustomer("Orlova", "Maria", null, null, null))),
        UPDATE((workflow, anna) ->
                workflow.update.handle(new UpdateCustomer(anna, 0, "Ivanova", "Anna", null, null, null))),
        REGISTER_VEHICLE((workflow, anna) -> workflow.registerVehicle.handle(
                new RegisterVehicle(anna, "Blue Cube", null, null, null, null, null, null, null))),
        // Nobody has this vehicle: who may change vehicles learns that, anybody else is refused before.
        CHANGE_VEHICLE((workflow, anna) -> assertThatThrownBy(() -> workflow.changeVehicle.handle(
                        new ChangeVehicle(VehicleId.newId(), 0, "Blue Cube", null, null, null, null, null, null, null)))
                .isInstanceOfSatisfying(RuntimeException.class, refused -> {
                    if (refused instanceof AccessDeniedException) {
                        throw refused;
                    }
                    assertThat(refused).isInstanceOf(NotFoundException.class);
                })),
        LIST_VEHICLE_CHOICES((workflow, anna) -> workflow.vehicleChoices.handle(new ListVehicleChoices())),
        ADD_VEHICLE_BRAND((workflow, anna) -> workflow.addVehicleBrand.handle(new AddVehicleBrand("Cube")));

        private final BiConsumer<CustomerTestWorkflow, CustomerId> action;

        UseCase(BiConsumer<CustomerTestWorkflow, CustomerId> action) {
            this.action = action;
        }
    }

    static Stream<Arguments> matrix() {
        List<Arguments> rows = new ArrayList<>();
        for (UseCase useCase : UseCase.values()) {
            rows.add(Arguments.of(useCase, "owner", OWNER, true));
            rows.add(Arguments.of(useCase, "front desk", FRONT_DESK, true));
            rows.add(Arguments.of(
                    useCase,
                    "mechanic",
                    MECHANIC,
                    useCase == UseCase.FIND || useCase == UseCase.LIST || useCase == UseCase.LIST_VEHICLE_CHOICES));
        }
        return rows.stream();
    }

    @ParameterizedTest(name = "{0} by {1}: allowed {3}")
    @MethodSource("matrix")
    void actionIsAllowedOnlyForItsRoles(UseCase useCase, String who, Actor actor, boolean allowed) {
        var workflow = new CustomerTestWorkflow();
        workflow.actor = OWNER;
        CustomerId anna = workflow.register.handle(new RegisterCustomer("Petrova", "Anna", null, null, null));
        Customer before = workflow.customers.findById(anna).orElseThrow();

        workflow.actor = actor;

        if (allowed) {
            assertThatCode(() -> useCase.action.accept(workflow, anna)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> useCase.action.accept(workflow, anna)).isInstanceOf(AccessDeniedException.class);
            assertThat(workflow.customers.count()).isOne();
            assertThat(workflow.customers.findById(anna)).contains(before);
            assertThat(workflow.vehicles.count()).isZero();
            assertThat(workflow.vehicleBrands.count()).isZero();
        }
    }
}
