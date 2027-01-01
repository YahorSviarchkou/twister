package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

class EstimateDeclinedScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void theVehicleWaitsToBeCollectedWithOnlyTheDiagnosisCharged() {
        OrderId id = estimated();

        workflow.declineEstimate.handle(
                new DeclineEstimate(id, workflow.stored(id).version(), "Too expensive"));

        assertThat(workflow.stored(id).status()).isEqualTo(READY);
        assertThat(workflow.stored(id).estimateTotal()).isEqualTo(Money.ZERO);
        assertThat(workflow.stored(id).diagnosis().orElseThrow().fee()).isEqualTo(new Money(500));
        assertThat(workflow.stored(id).items()).allMatch(item -> item.status() == WorkItemStatus.CANCELLED);

        workflow.handOver.handle(new HandOverOrder(id));

        assertThat(workflow.stored(id).status()).isEqualTo(HANDED_OVER);
    }

    @Test
    void anEstimateChangedMeanwhileIsNotDeclined() {
        OrderId id = estimated();
        long seen = workflow.stored(id).version();
        workflow.move(id, workflow.stored(id).items().getFirst().id(), WorkItemAction.CANCEL);

        assertThatThrownBy(() -> workflow.declineEstimate.handle(new DeclineEstimate(id, seen, "Too expensive")))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo("order.stale"));
        assertThat(workflow.stored(id).status()).isEqualTo(APPROVAL);
    }

    private OrderId estimated() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        return id;
    }
}
