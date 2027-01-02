package com.twister.workflow.print;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static com.twister.workflow.order.support.SwitchableActor.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.SubjectId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.workshop.ChangeWorkshop;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The front desk accepts a bike and prints the receipt and the tag; later anyone prints them again. Before the owner
 * fills in the workshop's details the documents come without them, on A4.
 */
class IntakeDocumentsScenarioTest {

    private final PrintTestWorkflow workflow = new PrintTestWorkflow();
    private CustomerId andrei;
    private VehicleId bike;

    @BeforeEach
    void andreiBringsHisBike() {
        workflow.intake.orders.session.switchTo(FRONT_DESK);
        andrei = workflow.intake.register.handle(
                new RegisterCustomer("Smirnov", "andrei", "Viktorovich", "+7 916 204-55-17", null));
        long merida = workflow.intake
                .addVehicleBrand
                .handle(new AddVehicleBrand("Merida"))
                .id();
        bike = workflow.intake.registerVehicle.handle(new RegisterVehicle(
                andrei, "Big.Nine 300", null, "Big.Nine", 2021, InMemoryVehicleTypes.BIKE, merida, null, null, null));
    }

    @Test
    void theDocumentsNameTheWorkshopTheCustomerAndTheVehicle() {
        setUpWorkshop(PaperFormat.ROLL_80);
        OrderId order = workflow.intake.order(andrei, bike, "Gears skip");

        IntakeDocuments documents = workflow.documents.handle(new ShowIntakeDocuments(order, false));

        assertThat(documents.workshopSetUp()).isTrue();
        assertThat(documents.workshop().name()).isEqualTo("Spitsa");
        assertThat(documents.terms()).isEqualTo("We keep the bike for 30 days.");
        assertThat(documents.paperFormat()).isEqualTo(PaperFormat.ROLL_80);
        assertThat(documents.number()).isEqualTo(new OrderNumber(2026, 1));
        assertThat(documents.acceptedAt()).isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 0));
        assertThat(documents.acceptedBy()).isEqualTo("Front desk");
        assertThat(documents.reprintedAt()).isNull();
        assertThat(documents.customerName()).isEqualTo("Smirnov andrei Viktorovich");
        assertThat(documents.customerShortName()).isEqualTo("Smirnov A. V.");
        assertThat(documents.customerPhone()).isEqualTo("+79162045517");
        assertThat(documents.vehicleName()).isEqualTo("Big.Nine 300");
        assertThat(documents.vehicleType()).isEqualTo("BIKE");
        assertThat(documents.vehicleBrand()).isEqualTo("Merida");
        assertThat(documents.vehicleModel()).isEqualTo("Big.Nine");
        assertThat(documents.complaint()).isEqualTo("Gears skip");
        assertThat(documents.dueDate()).isEqualTo(TestWorkflow.DUE);
    }

    @Test
    void beforeTheOwnerSetsUpTheWorkshopTheDocumentsHaveNoHeaderAndAreA4() {
        OrderId order = workflow.intake.order(andrei, bike, "Gears skip");

        IntakeDocuments documents = workflow.documents.handle(new ShowIntakeDocuments(order, false));

        assertThat(documents.workshopSetUp()).isFalse();
        assertThat(documents.workshop()).isNull();
        assertThat(documents.terms()).isNull();
        assertThat(documents.paperFormat()).isEqualTo(PaperFormat.A4);
        assertThat(documents.number()).isEqualTo(new OrderNumber(2026, 1));
    }

    @Test
    void theReceiptHasWhatWasNotedAtTheIntake() {
        var notes = new IntakeNotes("Scratched frame", "Charger, key");
        OrderId order = workflow.intake
                .orders
                .accept
                .handle(new AcceptOrder(andrei, bike.asSubject(), "Gears skip", notes, TestWorkflow.DUE))
                .id();

        assertThat(workflow.documents
                        .handle(new ShowIntakeDocuments(order, false))
                        .intake())
                .isEqualTo(notes);
    }

    @Test
    void aReprintShowsTheOrderAsItIsNow() {
        OrderId order = workflow.intake.order(andrei, bike, "Gears skip");
        workflow.intake.orders.changeDueDate.handle(
                new ChangeDueDate(order, TestWorkflow.DUE, TestWorkflow.DUE.plusDays(3)));
        setUpWorkshop(PaperFormat.A4);

        IntakeDocuments documents = workflow.documents.handle(new ShowIntakeDocuments(order, true));

        assertThat(documents.dueDate()).isEqualTo(TestWorkflow.DUE.plusDays(3));
        assertThat(documents.reprintedAt()).isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 0));
        assertThat(documents.workshopSetUp()).isTrue();
    }

    @Test
    void aVehicleWithOnlyANameAndACustomerWithoutPatronymicPrintWhatIsKnown() {
        CustomerId anna = workflow.intake.customer("Petrova", "Anna", "+375291234567");
        VehicleId scooter = workflow.intake.vehicle(anna, "Xiaomi 4 Pro");
        OrderId order = workflow.intake.order(anna, scooter, "Flat tyre");

        IntakeDocuments documents = workflow.documents.handle(new ShowIntakeDocuments(order, false));

        assertThat(documents.customerName()).isEqualTo("Petrova Anna");
        assertThat(documents.customerShortName()).isEqualTo("Petrova A.");
        assertThat(documents.vehicleName()).isEqualTo("Xiaomi 4 Pro");
        assertThat(documents.vehicleType()).isNull();
        assertThat(documents.vehicleBrand()).isNull();
        assertThat(documents.vehicleModel()).isNull();
    }

    // A subject the vehicle side does not know, as after a vertical's data was lost: the documents still print.
    @Test
    void anUnknownSubjectPrintsWithoutAVehicle() {
        SubjectId unknown = workflow.intake.orders.subjects.register("Somebody's bike");
        OrderId order = workflow.intake
                .orders
                .accept
                .handle(new AcceptOrder(andrei, unknown, "Noise", IntakeNotes.NONE, TestWorkflow.DUE))
                .id();

        IntakeDocuments documents = workflow.documents.handle(new ShowIntakeDocuments(order, false));

        assertThat(documents.vehicleName()).isNull();
        assertThat(documents.vehicleType()).isNull();
        assertThat(documents.complaint()).isEqualTo("Noise");
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void everyRoleMayPrintAgain(Role role) {
        OrderId order = workflow.intake.order(andrei, bike, "Gears skip");
        workflow.intake.orders.session.switchTo(role.actor);

        assertThat(workflow.documents
                        .handle(new ShowIntakeDocuments(order, false))
                        .number())
                .isEqualTo(new OrderNumber(2026, 1));
    }

    @Test
    void withoutTheRightToViewOrdersNothingIsRead() {
        OrderId order = workflow.intake.order(andrei, bike, "Gears skip");
        var denying = new ShowIntakeDocumentsHandler(
                workflow.intake.orders.queries,
                workflow.intake.vehicles,
                workflow.workshop.settings,
                workflow.intake.orders.session,
                (actor, permission) -> permission != Permission.ORDER_VIEW,
                workflow.intake.orders.clock);

        assertThatThrownBy(() -> denying.handle(new ShowIntakeDocuments(order, false)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anUnknownOrderIsNotFound() {
        assertThatThrownBy(
                        () -> workflow.documents.handle(new ShowIntakeDocuments(new OrderId(UUID.randomUUID()), false)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("order.notFound");
    }

    private void setUpWorkshop(PaperFormat format) {
        workflow.intake.orders.session.switchTo(OWNER);
        workflow.workshop.change.handle(new ChangeWorkshop(
                "Spitsa",
                "Lesnaya 14",
                "+7 495 120-44-80",
                null,
                null,
                null,
                "We keep the bike for 30 days.",
                null,
                format,
                null,
                0));
        workflow.intake.orders.session.switchTo(FRONT_DESK);
    }

    enum Role {
        OWNER_ROLE(OWNER),
        FRONT_DESK_ROLE(FRONT_DESK),
        MECHANIC_ROLE(MECHANIC);

        private final Actor actor;

        Role(Actor actor) {
            this.actor = actor;
        }
    }
}
