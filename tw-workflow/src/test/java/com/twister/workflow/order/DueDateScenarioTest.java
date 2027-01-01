package com.twister.workflow.order;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.TestWorkflow.DUE;
import static com.twister.workflow.order.support.TestWorkflow.NOW;
import static com.twister.workflow.order.support.TestWorkflow.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.DueDateChanged;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderAccepted;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.customer.InMemoryCustomerDao;
import com.twister.workflow.order.support.InMemoryOrderRepository;
import com.twister.workflow.order.support.KnownSubjects;
import com.twister.workflow.order.support.RecordingEventPublisher;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** The front desk promises a day at intake, moves it when the work takes longer, and late orders show as overdue. */
class DueDateScenarioTest {

    /** 22:30 UTC on 31 December is already 1 January in Moscow. */
    private static final Clock NEW_YEAR_IN_MOSCOW =
            Clock.fixed(Instant.parse("2026-12-31T22:30:00Z"), ZoneId.of("Europe/Moscow"));

    private static final LocalDate NEW_YEARS_DAY = LocalDate.of(2027, 1, 1);

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void dueDateIsPromisedAtIntakeAndMovedWhenTheWorkTakesLonger() {
        workflow.session.switchTo(FRONT_DESK);
        OrderId id = workflow.accept.handle(workflow.intake("Brakes squeal")).id();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(DUE);
        assertThat(workflow.events.published(OrderAccepted.class))
                .extracting(OrderAccepted::dueDate)
                .containsExactly(DUE);

        LocalDate later = DUE.plusDays(3);
        workflow.changeDueDate.handle(new ChangeDueDate(id, DUE, later));

        assertThat(workflow.stored(id).dueDate()).isEqualTo(later);
        assertThat(workflow.events.published(DueDateChanged.class))
                .containsExactly(new DueDateChanged(id, DUE, later, FRONT_DESK.userId(), NOW));
    }

    @Test
    void aMoveFromADateChangedMeanwhileDoesNotStoreChangesOrPublishEvents() {
        OrderId id = workflow.newOrder();
        var command = new ChangeDueDate(id, DUE, DUE.plusDays(1));
        workflow.changeDueDate.handle(new ChangeDueDate(id, DUE, DUE.plusDays(2)));
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.changeDueDate.handle(command))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.dueDate.changed"));
        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    @Test
    void aMoveFromTheShownDateGoesThroughAfterTheStatusChanged() {
        OrderId id = workflow.newOrder();
        var command = new ChangeDueDate(id, DUE, DUE.plusDays(1));
        workflow.startDiagnosis.handle(new StartDiagnosis(id));

        workflow.changeDueDate.handle(command);

        assertThat(workflow.stored(id).dueDate()).isEqualTo(DUE.plusDays(1));
    }

    @Test
    void anOrderIsOverdueUntilItsWorkIsDone() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Anna"));
        LocalDate dayAfterDue = DUE.plusDays(1);

        assertThat(workflow.stored(id).isOverdue(DUE)).isFalse();
        assertThat(workflow.stored(id).isOverdue(dayAfterDue)).isTrue();

        workflow.move(id, item, WorkItemAction.START);
        workflow.move(id, item, WorkItemAction.FINISH);

        assertThat(workflow.stored(id).isOverdue(dayAfterDue)).isFalse();
    }

    @Test
    void dueDateCannotMoveIntoThePastNorAfterHandOver() {
        OrderId id = workflow.newOrder();

        assertThatThrownBy(() -> workflow.changeDueDate.handle(new ChangeDueDate(id, DUE, TODAY.minusDays(1))))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.dueDate.past"));
        workflow.cancel(id, "Customer took the bike back");
        int published = workflow.events.published().size();

        assertThatThrownBy(() -> workflow.changeDueDate.handle(new ChangeDueDate(id, DUE, DUE.plusDays(1))))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.dueDate.locked"));
        assertThat(workflow.stored(id).dueDate()).isEqualTo(DUE);
        assertThat(workflow.events.published()).hasSize(published);
    }

    @Test
    void todayIsTheDayInTheWorkshopZone() {
        var customers = new InMemoryCustomerDao();
        var subjects = new KnownSubjects();
        var orders = new InMemoryOrderRepository();
        var events = new RecordingEventPublisher();
        var session = new SwitchableActor();
        var access = new RolePermissions();
        var accept = new AcceptOrderHandler(orders, customers, subjects, events, session, NEW_YEAR_IN_MOSCOW, access);
        var changeDueDate = new ChangeDueDateHandler(
                new OrderChanges(orders, events, session, NEW_YEAR_IN_MOSCOW, access), NEW_YEAR_IN_MOSCOW);

        // Still 31 December in UTC, but the workshop already lives on 1 January.
        assertThatThrownBy(() -> accept.handle(new AcceptOrder(
                        customers.register("Smirnov"),
                        subjects.register(),
                        "Flat tyre",
                        IntakeNotes.NONE,
                        NEW_YEARS_DAY.minusDays(1))))
                .isInstanceOf(DomainException.class);
        OrderId id = accept.handle(new AcceptOrder(
                        customers.register("Smirnov"),
                        subjects.register(),
                        "Flat tyre",
                        IntakeNotes.NONE,
                        NEW_YEARS_DAY))
                .id();
        assertThatThrownBy(() -> changeDueDate.handle(new ChangeDueDate(id, NEW_YEARS_DAY, NEW_YEARS_DAY.minusDays(1))))
                .isInstanceOf(DomainException.class);

        changeDueDate.handle(new ChangeDueDate(id, NEW_YEARS_DAY, NEW_YEARS_DAY.plusDays(2)));

        assertThat(orders.get(id).dueDate()).isEqualTo(NEW_YEARS_DAY.plusDays(2));
    }
}
