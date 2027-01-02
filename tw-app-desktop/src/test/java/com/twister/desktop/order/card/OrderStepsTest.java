package com.twister.desktop.order.card;

import static com.twister.desktop.order.card.OrderSteps.State.CANCELLED;
import static com.twister.desktop.order.card.OrderSteps.State.CURRENT;
import static com.twister.desktop.order.card.OrderSteps.State.DONE;
import static com.twister.desktop.order.card.OrderSteps.State.FUTURE;
import static com.twister.desktop.order.card.OrderSteps.State.SKIPPED;
import static com.twister.domain.order.OrderStatus.ACCEPTED;
import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.DIAGNOSIS;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.order.card.OrderSteps.OrderStep;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.DeclineEstimate;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.ReturnToDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderStepsTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void startsWithAcceptanceAndFiveFutureSteps() {
        assertThat(steps(workflow.newOrder()))
                .containsExactly(
                        new OrderStep(ACCEPTED, CURRENT, TestWorkflow.NOW, "Owner", false),
                        new OrderStep(DIAGNOSIS, FUTURE, null, null, false),
                        new OrderStep(APPROVAL, FUTURE, null, null, false),
                        new OrderStep(IN_PROGRESS, FUTURE, null, null, false),
                        new OrderStep(READY, FUTURE, null, null, false),
                        new OrderStep(HANDED_OVER, FUTURE, null, null, false));
    }

    @Test
    void recordsWhenAndByWhomTheOrderEnteredEachStep() {
        var id = estimateInApproval();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        advance();
        approve(id);

        assertThat(steps(id))
                .extracting(OrderStep::state, OrderStep::at, OrderStep::byName)
                .containsExactly(
                        tuple(DONE, TestWorkflow.NOW, "Owner"),
                        tuple(DONE, TestWorkflow.NOW, "Owner"),
                        tuple(DONE, TestWorkflow.NOW.plusSeconds(60), "Owner"),
                        tuple(CURRENT, TestWorkflow.NOW.plusSeconds(120), "Front desk"),
                        tuple(FUTURE, null, null),
                        tuple(FUTURE, null, null));
    }

    @Test
    void inProgressUsesTheLatestEntryOnEitherSideOfWaitingForParts() {
        var id = estimateInApproval();
        approve(id);
        var item = workflow.stored(id).items().getFirst().id();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        advance();
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);

        assertThat(steps(id).get(3))
                .isEqualTo(new OrderStep(IN_PROGRESS, CURRENT, workflow.clock.instant(), "Mechanic", true));

        advance();
        workflow.move(id, item, WorkItemAction.PARTS_ARRIVED);

        assertThat(steps(id).get(3))
                .isEqualTo(new OrderStep(IN_PROGRESS, CURRENT, workflow.clock.instant(), "Mechanic", false));
    }

    @Test
    void cancellingTheLastWaitingItemKeepsWhenTheRepairStepWasEntered() {
        var id = workflow.diagnosedOrder();
        var done = workflow.addItem(id, 100);
        var waiting = workflow.addItem(id, 200);
        advance();
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        approve(id);
        workflow.move(id, done, WorkItemAction.START);
        workflow.move(id, done, WorkItemAction.FINISH);
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        advance();
        workflow.move(id, waiting, WorkItemAction.WAIT_FOR_PARTS);
        var waitingSince = workflow.clock.instant();
        workflow.session.switchTo(SwitchableActor.OWNER);
        advance();
        workflow.move(id, waiting, WorkItemAction.CANCEL);

        assertThat(steps(id).subList(3, 5))
                .containsExactly(
                        new OrderStep(IN_PROGRESS, DONE, waitingSince, "Mechanic", false),
                        new OrderStep(READY, CURRENT, workflow.clock.instant(), "Owner", false));
    }

    @Test
    void anEstimateApprovedAtOnceShowsTheApprovalStepAtSubmission() {
        var id = workflow.diagnosedOrder();
        workflow.addItem(id, 100);
        workflow.approveWithoutCallBelow(1_000_000);
        advance();
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThat(steps(id).subList(2, 4))
                .containsExactly(
                        new OrderStep(APPROVAL, DONE, workflow.clock.instant(), "Owner", false),
                        new OrderStep(IN_PROGRESS, CURRENT, workflow.clock.instant(), "Owner", false));
    }

    @Test
    void backInDiagnosisTheStepsSkippedWithoutRepairAreAheadAgain() {
        var id = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        advance();
        workflow.returnToDiagnosis.handle(
                new ReturnToDiagnosis(id, workflow.stored(id).version(), "Agreed after all"));

        assertThat(steps(id))
                .extracting(OrderStep::state)
                .containsExactly(DONE, CURRENT, FUTURE, FUTURE, FUTURE, FUTURE);
        assertThat(steps(id).get(1).at()).isEqualTo(workflow.clock.instant());
    }

    @Test
    void anEstimateSubmittedAgainShowsItsOwnApprovalStepNotTheWithdrawnOne() {
        var id = estimateInApproval();
        advance();
        workflow.returnToDiagnosis.handle(
                new ReturnToDiagnosis(id, workflow.stored(id).version(), "Wrong price"));
        workflow.approveWithoutCallBelow(1_000_000);
        advance();
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThat(steps(id).get(2)).isEqualTo(new OrderStep(APPROVAL, DONE, workflow.clock.instant(), "Owner", false));
    }

    @Test
    void closingWithoutRepairSkipsApprovalAndInProgress() {
        var id = workflow.diagnosedOrder();
        advance();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));

        var steps = steps(id);
        assertThat(steps).extracting(OrderStep::state).containsExactly(DONE, DONE, SKIPPED, SKIPPED, CURRENT, FUTURE);
        assertThat(steps.subList(2, 5))
                .containsExactly(
                        new OrderStep(APPROVAL, SKIPPED, null, null, false),
                        new OrderStep(IN_PROGRESS, SKIPPED, null, null, false),
                        new OrderStep(READY, CURRENT, workflow.clock.instant(), "Owner", false));

        workflow.handOver(id);
        assertThat(steps(id)).extracting(OrderStep::state).containsExactly(DONE, DONE, SKIPPED, SKIPPED, DONE, DONE);
    }

    @Test
    void aDeclinedEstimateSkipsOnlyTheRepair() {
        var id = estimateInApproval();
        advance();
        workflow.declineEstimate.handle(
                new DeclineEstimate(id, workflow.stored(id).version(), "Too expensive"));

        assertThat(steps(id)).extracting(OrderStep::state).containsExactly(DONE, DONE, DONE, SKIPPED, CURRENT, FUTURE);
    }

    @Test
    void cancellationUsesTheTimeAndActorOfCancellationOnTheApprovalStep() {
        var id = estimateInApproval();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        advance();
        workflow.cancel(id, "Estimate declined");

        var card = workflow.openOrder.handle(new OpenOrder(id));
        var steps = OrderSteps.of(card);
        assertThat(steps).extracting(OrderStep::state).containsExactly(DONE, DONE, CANCELLED, FUTURE, FUTURE, FUTURE);
        assertThat(steps.get(2))
                .isEqualTo(new OrderStep(APPROVAL, CANCELLED, workflow.clock.instant(), "Front desk", false));
        assertThat(OrderSteps.cancellationNote(card)).isEqualTo("Estimate declined");
    }

    @Test
    void cancellingWhileWaitingMarksInProgressAsCancelled() {
        var id = estimateInApproval();
        approve(id);
        var item = workflow.stored(id).items().getFirst().id();
        advance();
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);
        advance();
        workflow.cancel(id, "Parts unavailable");

        var steps = steps(id);
        assertThat(steps).extracting(OrderStep::state).containsExactly(DONE, DONE, DONE, CANCELLED, FUTURE, FUTURE);
        assertThat(steps.get(3))
                .isEqualTo(new OrderStep(IN_PROGRESS, CANCELLED, workflow.clock.instant(), "Owner", false));
    }

    @Test
    void handoverCompletesTheLastStepAndKeepsTheLatestRepairTime() {
        var id = estimateInApproval();
        approve(id);
        var item = workflow.stored(id).items().getFirst().id();
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);
        advance();
        workflow.move(id, item, WorkItemAction.PARTS_ARRIVED);
        var resumedAt = workflow.clock.instant();
        advance();
        workflow.move(id, item, WorkItemAction.FINISH);
        advance();
        workflow.handOver(id);

        var steps = steps(id);
        assertThat(steps).extracting(OrderStep::state).containsExactly(DONE, DONE, DONE, DONE, DONE, DONE);
        assertThat(steps.get(3)).isEqualTo(new OrderStep(IN_PROGRESS, DONE, resumedAt, "Owner", false));
        assertThat(steps.getLast())
                .isEqualTo(new OrderStep(HANDED_OVER, DONE, workflow.clock.instant(), "Owner", false));
    }

    private OrderId estimateInApproval() {
        var id = workflow.diagnosedOrder();
        workflow.addItem(id, 100);
        advance();
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        return id;
    }

    private void approve(OrderId id) {
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Olga"));
    }

    private List<OrderStep> steps(OrderId id) {
        return OrderSteps.of(workflow.openOrder.handle(new OpenOrder(id)));
    }

    private void advance() {
        workflow.clock.advance(Duration.ofMinutes(1));
    }
}
