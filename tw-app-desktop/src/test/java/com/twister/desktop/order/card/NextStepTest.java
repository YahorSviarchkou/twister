package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.order.card.NextStep.Condition;
import com.twister.desktop.order.card.NextStep.Target;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

/** One order from the intake to the end: each time the card says what moves it on. */
class NextStepTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void theDiagnosisNamesWhatIsMissingAndLeadsThere() {
        OrderId id = workflow.newOrder();
        assertThat(next(id).key()).isEqualTo("orderCard.next.ACCEPTED");

        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        assertThat(next(id).conditions())
                .containsExactly(
                        new Condition("orderCard.next.DIAGNOSIS.findings", false),
                        new Condition("orderCard.next.DIAGNOSIS.work", false));
        assertThat(next(id).target()).isEqualTo(Target.FINDINGS);

        OrderId diagnosed = workflow.diagnosedOrder();
        assertThat(next(diagnosed).conditions()).extracting(Condition::met).containsExactly(true, false);
        assertThat(next(diagnosed).target()).isEqualTo(Target.NEW_ITEM);

        workflow.addItem(diagnosed, 0);
        assertThat(next(diagnosed).key()).isEqualTo("orderCard.next.DIAGNOSIS");
        assertThat(next(diagnosed).conditions()).isEmpty();
    }

    @Test
    void theRepairCountsTheWorkAndThenAsksForTheDecision() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId first = workflow.addItem(id, 1_000);
        WorkItemId second = workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        assertThat(next(id).key()).isEqualTo("orderCard.next.APPROVAL");

        approve(id);
        assertThat(next(id).args()).containsExactly(0, 2);
        assertThat(next(id).target()).isEqualTo(Target.WORK_ITEMS);

        finish(id, first);
        assertThat(next(id).args()).containsExactly(1, 2);

        workflow.proposeExtraWork(id, 1_200);
        finish(id, second);
        assertThat(next(id).key()).isEqualTo("orderCard.next.IN_PROGRESS.proposed");
    }

    @Test
    void afterTheWorkTheVehicleIsHandedOverAndADebtStays() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        approve(id);
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);
        assertThat(next(id).key()).isEqualTo("orderCard.next.WAITING_FOR_PARTS");
        workflow.move(id, item, WorkItemAction.PARTS_ARRIVED);
        workflow.move(id, item, WorkItemAction.FINISH);
        assertThat(next(id).key()).isEqualTo("orderCard.next.READY");

        workflow.handOver(id);
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(next(id).key()).isEqualTo("orderCard.next.HANDED_OVER.owed");

        workflow.pay(id, workflow.stored(id).balance().due().minor());
        assertThat(next(id)).isNull();
    }

    @Test
    void aCancelledOrderAsksForNothing() {
        OrderId id = workflow.newOrder();
        workflow.cancel(id, "Changed mind");

        assertThat(next(id)).isNull();
    }

    private void approve(OrderId id) {
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));
    }

    private void finish(OrderId id, WorkItemId item) {
        workflow.move(id, item, WorkItemAction.START);
        workflow.move(id, item, WorkItemAction.FINISH);
    }

    private NextStep next(OrderId id) {
        return NextStep.of(workflow.openOrder.handle(new OpenOrder(id)));
    }
}
