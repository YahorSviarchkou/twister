package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.EstimateApproved;
import com.twister.domain.order.EstimateReady;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.shared.StatusChange;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

class AutoApprovalScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void smallEstimateIsApprovedWithoutACall() {
        workflow.approveWithoutCallBelow(5_000);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 4_999);

        workflow.submitEstimate.handle(new SubmitEstimate(id));

        RepairOrder order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(IN_PROGRESS);
        assertThat(order.history()).extracting(StatusChange::to).endsWith(APPROVAL, IN_PROGRESS);
        assertThat(order.approval().orElseThrow().channel()).isEqualTo(ApprovalChannel.AUTOMATIC);
        assertThat(workflow.events.published(EstimateApproved.class)).hasSize(1);
        assertThat(workflow.events.published(EstimateReady.class)).isEmpty();
    }

    @Test
    void estimateAtTheThresholdStillNeedsTheCustomer() {
        workflow.approveWithoutCallBelow(5_000);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 5_000);

        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThat(workflow.stored(id).status()).isEqualTo(APPROVAL);
        assertThat(workflow.stored(id).approval()).isEmpty();
        assertThat(workflow.events.published(EstimateReady.class)).hasSize(1);
    }

    @Test
    void withoutAThresholdEveryEstimateNeedsTheCustomer() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 1);

        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThat(workflow.stored(id).status()).isEqualTo(APPROVAL);
    }
}
