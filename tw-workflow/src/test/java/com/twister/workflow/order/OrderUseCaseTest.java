package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.customer.InMemoryCustomerDao;
import com.twister.workflow.order.support.InMemoryOrderRepository;
import com.twister.workflow.order.support.KnownSubjects;
import com.twister.workflow.order.support.RecordingEventPublisher;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What every order use case does around the aggregate: find the order, save it, publish only what was saved. */
class OrderUseCaseTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void unknownOrderIsReported() {
        OrderId unknown = OrderId.newId();

        assertThatThrownBy(() -> workflow.startDiagnosis.handle(new StartDiagnosis(unknown)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("order.notFound"));
    }

    @Test
    void orderForAnUnknownCustomerIsRejected() {
        var command = new AcceptOrder(
                new CustomerId(UUID.randomUUID()),
                workflow.subjects.register(),
                "Makes a noise",
                IntakeNotes.NONE,
                TestWorkflow.DUE);

        assertThatThrownBy(() -> workflow.accept.handle(command))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("customer.notFound"));
        assertThat(workflow.events.published()).isEmpty();
    }

    @Test
    void orderForAnUnknownSubjectIsRejectedWithoutUsingANumber() {
        var command = new AcceptOrder(
                workflow.customers.register("Ivanova"),
                new SubjectId(UUID.randomUUID()),
                "Makes a noise",
                IntakeNotes.NONE,
                TestWorkflow.DUE);

        assertThatThrownBy(() -> workflow.accept.handle(command))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("subject.notFound"));
        assertThat(workflow.events.published()).isEmpty();
        assertThat(workflow.accept.handle(workflow.intake("Flat tyre")).number())
                .isEqualTo(new OrderNumber(2026, 1));
    }

    @Test
    void rejectedActionChangesNothingAndPublishesNothing() {
        OrderId id = workflow.newOrder();
        int published = workflow.events.published().size();

        assertThatThrownBy(() -> workflow.handOver(id)).isInstanceOf(DomainException.class);

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(workflow.events.published()).hasSize(published);
    }

    @Test
    void manualApprovalNeedsAPersonAndAManualChannel() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThatThrownBy(() -> workflow.approveEstimate.handle(
                        new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.approval.approvedBy"));
        assertThatThrownBy(() -> workflow.approveEstimate.handle(
                        new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.AUTOMATIC, "System")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.approval.channel"));
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.APPROVAL);
    }

    @Test
    void eventsOfAChangeThatFailedToSaveAreNotPublished() {
        var failing = new InMemoryOrderRepository() {
            boolean failSaves;

            @Override
            public void save(RepairOrder order) {
                if (failSaves) {
                    throw new StaleDataException("order", order.id());
                }
                super.save(order);
            }
        };
        var workflowOverFailingStore = new TestWorkflow(failing);
        OrderId id = workflowOverFailingStore.newOrder();
        int published = workflowOverFailingStore.events.published().size();
        failing.failSaves = true;

        assertThatThrownBy(() -> workflowOverFailingStore.startDiagnosis.handle(new StartDiagnosis(id)))
                .isInstanceOf(StaleDataException.class);

        assertThat(workflowOverFailingStore.events.published()).hasSize(published);
        assertThat(failing.get(id).status()).isEqualTo(OrderStatus.ACCEPTED);
    }

    @Test
    void orderNumberTakesTheYearOfTheWorkshopZone() {
        // 22:30 UTC on 31 December is already 1 January in Moscow.
        var newYearInMoscow = Clock.fixed(Instant.parse("2026-12-31T22:30:00Z"), ZoneId.of("Europe/Moscow"));
        var customers = new InMemoryCustomerDao();
        var subjects = new KnownSubjects();
        var handler = new AcceptOrderHandler(
                new InMemoryOrderRepository(),
                customers,
                subjects,
                new RecordingEventPublisher(),
                new SwitchableActor(),
                newYearInMoscow,
                new RolePermissions());

        AcceptedOrder accepted = handler.handle(new AcceptOrder(
                customers.register("Smirnov"),
                subjects.register(),
                "Flat tyre",
                IntakeNotes.NONE,
                LocalDate.of(2027, 1, 4)));

        assertThat(accepted.number()).isEqualTo(new OrderNumber(2027, 1));
    }
}
