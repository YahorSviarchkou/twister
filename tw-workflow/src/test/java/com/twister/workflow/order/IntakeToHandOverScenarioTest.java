package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.ACCEPTED;
import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.DIAGNOSIS;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;
import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.EstimateApproved;
import com.twister.domain.order.EstimateReady;
import com.twister.domain.order.OrderAccepted;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatusChanged;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The done-when of #10: one order from intake to handover, through the real use cases. */
class IntakeToHandOverScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void bikeGoesFromIntakeToHandOver() {
        workflow.approveWithoutCallBelow(10_000);

        // The front desk takes the bike in.
        workflow.session.switchTo(FRONT_DESK);
        AcceptedOrder accepted = workflow.accept.handle(workflow.intake("Brakes squeal"));
        OrderId id = accepted.id();
        assertThat(accepted.number()).isEqualTo(new OrderNumber(2026, 1));

        // The mechanic diagnoses it and puts together the estimate.
        workflow.session.switchTo(MECHANIC);
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, "Worn brake pads, loose chain", new Money(1_000)));
        WorkItemId chain = workflow.addWorkItem.handle(new AddWorkItem(id, 7, new Money(3_000), List.of()));
        WorkItemId brakes = workflow.addWorkItem.handle(
                new AddWorkItem(id, 8, new Money(2_000), List.of(new PartLine(42, 2, new Money(4_500)))));
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        assertThat(workflow.stored(id).status()).isEqualTo(APPROVAL);

        // The estimate is above the threshold, so the front desk calls the customer.
        workflow.session.switchTo(FRONT_DESK);
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Anna Petrova"));

        // The mechanic does the work; the brake pads are not in stock.
        workflow.session.switchTo(MECHANIC);
        workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                id,
                chain,
                WorkItemStatus.CREATED,
                WorkItemAction.START,
                workflow.stored(id).version()));
        workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                id,
                chain,
                WorkItemStatus.IN_PROGRESS,
                WorkItemAction.FINISH,
                workflow.stored(id).version()));
        workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                id,
                brakes,
                WorkItemStatus.CREATED,
                WorkItemAction.WAIT_FOR_PARTS,
                workflow.stored(id).version()));
        assertThat(workflow.stored(id).status()).isEqualTo(WAITING_FOR_PARTS);
        workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                id,
                brakes,
                WorkItemStatus.WAITING_FOR_PARTS,
                WorkItemAction.PARTS_ARRIVED,
                workflow.stored(id).version()));
        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                id,
                brakes,
                WorkItemStatus.IN_PROGRESS,
                WorkItemAction.FINISH,
                workflow.stored(id).version()));
        assertThat(workflow.stored(id).status()).isEqualTo(READY);

        // The customer collects the bike.
        workflow.session.switchTo(FRONT_DESK);
        workflow.handOver.handle(new HandOverOrder(id));

        RepairOrder order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(HANDED_OVER);
        assertThat(order.history())
                .extracting(StatusChange::to)
                .containsExactly(
                        ACCEPTED, DIAGNOSIS, APPROVAL, IN_PROGRESS, WAITING_FOR_PARTS, IN_PROGRESS, READY, HANDED_OVER);
        assertThat(order.history().getFirst().by()).isEqualTo(FRONT_DESK.userId());
        assertThat(order.history().get(1).by()).isEqualTo(MECHANIC.userId());
        assertThat(order.item(chain).history())
                .extracting(StatusChange::to)
                .containsExactly(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS, WorkItemStatus.DONE);
        assertThat(order.item(brakes).history())
                .extracting(StatusChange::to)
                .containsExactly(
                        WorkItemStatus.CREATED,
                        WorkItemStatus.WAITING_FOR_PARTS,
                        WorkItemStatus.IN_PROGRESS,
                        WorkItemStatus.DONE);
        assertThat(order.estimateTotal()).isEqualTo(new Money(3_000 + 2_000 + 2 * 4_500));
        assertThat(order.diagnosis().orElseThrow().fee()).isEqualTo(new Money(1_000));
        assertThat(order.approval().orElseThrow()).satisfies(approval -> {
            assertThat(approval.channel()).isEqualTo(ApprovalChannel.PHONE);
            assertThat(approval.approvedBy()).isEqualTo("Anna Petrova");
            assertThat(approval.total()).isEqualTo(new Money(14_000));
            assertThat(approval.recordedBy()).isEqualTo(FRONT_DESK.userId());
        });

        assertThat(workflow.events.published().getFirst()).isInstanceOf(OrderAccepted.class);
        assertThat(workflow.events.published(OrderStatusChanged.class))
                .extracting(OrderStatusChanged::to)
                .containsExactly(DIAGNOSIS, APPROVAL, IN_PROGRESS, WAITING_FOR_PARTS, IN_PROGRESS, READY, HANDED_OVER);
        assertThat(workflow.events.published(EstimateReady.class)).hasSize(1);
        assertThat(workflow.events.published(EstimateApproved.class)).hasSize(1);
    }

    @Test
    void orderNumbersCountUpWithinTheYear() {
        var command = workflow.intake("Flat tyre");

        workflow.accept.handle(command);
        AcceptedOrder second = workflow.accept.handle(command);

        assertThat(second.number()).hasToString("2026-0002");
    }
}
