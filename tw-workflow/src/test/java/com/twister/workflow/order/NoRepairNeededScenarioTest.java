package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.fsm.GuardViolationException;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

class NoRepairNeededScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void bikeWithNothingToRepairIsHandedBackAfterDiagnosis() {
        OrderId id = workflow.diagnosedOrder();

        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        assertThat(workflow.stored(id).status()).isEqualTo(READY);
        workflow.handOver.handle(new HandOverOrder(id));

        assertThat(workflow.stored(id).status()).isEqualTo(HANDED_OVER);
        assertThat(workflow.stored(id).diagnosis().orElseThrow().fee()).isEqualTo(new Money(500));
        assertThat(workflow.stored(id).items()).isEmpty();
    }

    @Test
    void anEstimateCannotGoOutBeforeTheDiagnosisIsRecorded() {
        OrderId id = workflow.newOrder();
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        workflow.addItem(id, 1_000);

        assertThatThrownBy(() -> workflow.submitEstimate.handle(new SubmitEstimate(id)))
                .isInstanceOf(GuardViolationException.class)
                .satisfies(
                        e -> assertThat(((GuardViolationException) e).reason()).isEqualTo("order.diagnosis.missing"));
    }

    @Test
    void anOrderWithWorkCannotBeClosedWithoutRepair() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 1_000);

        assertThatThrownBy(() -> workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id)))
                .isInstanceOf(GuardViolationException.class);
        assertThat(workflow.stored(id).history()).hasSize(2);
    }
}
