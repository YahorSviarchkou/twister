package com.twister.workflow.vehicle;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.ShowCustomerOrders;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A customer brings the same bike back over a season: its service book lists every visit newest first, with the work
 * and the parts, while the customer card lists the orders of all their vehicles.
 */
class ServiceBookScenarioTest {

    private static final long CHAIN = 7;
    private static final long BRAKES = 8;
    private static final long PADS = 42;

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private CustomerId anna;
    private VehicleId bike;
    private VehicleId scooter;

    @BeforeEach
    void annaHasABikeAndAScooter() {
        workflow.orders.queries.nameServiceType(CHAIN, "Chain replacement");
        workflow.orders.queries.nameServiceType(BRAKES, "Brake service");
        workflow.orders.queries.nameSpare(PADS, "Brake pads");
        workflow.orders.session.switchTo(FRONT_DESK);
        anna = workflow.customer("Petrova", "Anna", "+375291234567");
        bike = workflow.vehicle(anna, "Merida Big.Nine");
        scooter = workflow.vehicle(anna, "Xiaomi 4 Pro");
    }

    @Test
    void serviceBookListsTheVehicleVisitsNewestFirstWithWorkAndParts() {
        Instant firstVisit = TestWorkflow.NOW;
        OrderId repaired = repairedAndHandedOver();
        workflow.orders.clock.advance(Duration.ofDays(30));
        OrderId scooterOrder = workflow.order(anna, scooter, "Flat tyre");
        workflow.orders.clock.advance(Duration.ofDays(30));
        Instant secondVisit = workflow.orders.clock.instant();
        OrderId cancelled = workflow.order(anna, bike, "Gears skip");
        workflow.orders.cancel.handle(new CancelOrder(cancelled, OrderStatus.ACCEPTED, "Fixed it himself"));

        List<ServiceRecord> book = workflow.serviceBook.handle(new ShowServiceBook(bike));

        assertThat(book).extracting(ServiceRecord::order).containsExactly(cancelled, repaired);
        ServiceRecord latest = book.getFirst();
        assertThat(latest.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(latest.acceptedAt()).isEqualTo(secondVisit);
        assertThat(latest.handedOverAt()).isNull();
        assertThat(latest.findings()).isNull();
        assertThat(latest.jobs()).isEmpty();
        ServiceRecord first = book.getLast();
        assertThat(first.number()).isEqualTo(new OrderNumber(2026, 1));
        assertThat(first.status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(first.acceptedAt()).isEqualTo(firstVisit);
        assertThat(first.handedOverAt()).isEqualTo(firstVisit.plus(Duration.ofDays(2)));
        assertThat(first.complaint()).isEqualTo("Brakes squeal");
        assertThat(first.findings()).isEqualTo("Worn brake pads, stretched chain");
        // The diagnosis fee is not part of the work.
        assertThat(first.total()).isEqualTo(new Money(3_000 + 2_000 + 2 * 1_250));
        assertThat(first.jobs())
                .extracting(
                        ServiceRecord.Job::service,
                        ServiceRecord.Job::status,
                        ServiceRecord.Job::labour,
                        ServiceRecord.Job::total)
                .containsExactly(
                        tuple("Chain replacement", WorkItemStatus.DONE, new Money(3_000), new Money(3_000)),
                        tuple("Brake service", WorkItemStatus.DONE, new Money(2_000), new Money(4_500)));
        assertThat(first.jobs().getLast().parts())
                .containsExactly(new OrderCard.Part(PADS, "Brake pads", 2, new Money(1_250), new Money(2_500)));

        assertThat(workflow.serviceBook.handle(new ShowServiceBook(scooter)))
                .extracting(ServiceRecord::order)
                .containsExactly(scooterOrder);
        assertThat(workflow.customerOrders.handle(new ShowCustomerOrders(anna)))
                .extracting(BoardRow::id, BoardRow::subjectName)
                .containsExactly(
                        tuple(cancelled, "Merida Big.Nine"),
                        tuple(scooterOrder, "Xiaomi 4 Pro"),
                        tuple(repaired, "Merida Big.Nine"));
    }

    @Test
    void ordersAcceptedAtTheSameMomentAreNewestByNumber() {
        OrderId one = workflow.order(anna, bike, "Brakes squeal");
        OrderId two = workflow.order(anna, bike, "Gears skip");

        assertThat(workflow.serviceBook.handle(new ShowServiceBook(bike)))
                .extracting(ServiceRecord::order)
                .containsExactly(two, one);
    }

    @Test
    void aNewVehicleHasAnEmptyBookAndANewCustomerNoOrders() {
        CustomerId maria = workflow.customer("Orlova", "Maria", null);
        VehicleId hers = workflow.vehicle(maria, "Stels Navigator");
        workflow.order(anna, bike, "Brakes squeal");

        assertThat(workflow.serviceBook.handle(new ShowServiceBook(hers))).isEmpty();
        assertThat(workflow.customerOrders.handle(new ShowCustomerOrders(maria)))
                .isEmpty();
    }

    @Test
    void unknownVehicleHasNoBook() {
        assertThatThrownBy(() -> workflow.serviceBook.handle(new ShowServiceBook(VehicleId.newId())))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("vehicle.notFound"));
    }

    @Test
    void mechanicReadsTheBookAndTheOrders() {
        workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.session.switchTo(MECHANIC);

        assertThat(workflow.serviceBook.handle(new ShowServiceBook(bike))).hasSize(1);
        assertThat(workflow.customerOrders.handle(new ShowCustomerOrders(anna))).hasSize(1);
    }

    /** The bike's first visit: diagnosed, both items done, handed over two days after the intake. */
    private OrderId repairedAndHandedOver() {
        OrderId id = workflow.order(anna, bike, "Brakes squeal");
        var orders = workflow.orders;
        orders.session.switchTo(MECHANIC);
        orders.startDiagnosis.handle(new StartDiagnosis(id));
        orders.recordDiagnosis.handle(new RecordDiagnosis(id, "Worn brake pads, stretched chain", new Money(500)));
        WorkItemId chain = orders.addWorkItem.handle(new AddWorkItem(id, CHAIN, new Money(3_000), List.of()));
        WorkItemId brakes = orders.addWorkItem.handle(
                new AddWorkItem(id, BRAKES, new Money(2_000), List.of(new PartLine(PADS, 2, new Money(1_250)))));
        orders.submitEstimate.handle(new SubmitEstimate(id));
        orders.session.switchTo(FRONT_DESK);
        orders.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.PHONE, "Anna Petrova"));
        orders.session.switchTo(MECHANIC);
        for (WorkItemId item : List.of(chain, brakes)) {
            orders.move(id, item, WorkItemAction.START);
            orders.move(id, item, WorkItemAction.FINISH);
        }
        orders.clock.advance(Duration.ofDays(2));
        orders.session.switchTo(FRONT_DESK);
        orders.handOver.handle(new HandOverOrder(id));
        return id;
    }
}
