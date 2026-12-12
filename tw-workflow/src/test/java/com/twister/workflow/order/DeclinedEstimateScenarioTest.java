package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.CANCELLED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.fsm.IllegalTransitionException;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

class DeclinedEstimateScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void declinedEstimateCancelsTheOrderAndItsWork() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 30_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        workflow.cancel.handle(new CancelOrder(id, OrderStatus.APPROVAL, "Customer declined the estimate"));

        RepairOrder order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(CANCELLED);
        assertThat(order.history().getLast().note()).isEqualTo("Customer declined the estimate");
        assertThat(order.item(item).status()).isEqualTo(WorkItemStatus.CANCELLED);
        assertThat(order.availableActions()).isEmpty();
        assertThatThrownBy(() -> workflow.handOver.handle(new HandOverOrder(id)))
                .isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void staleCancellationDoesNotStoreChangesOrPublishEvents() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 30_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        var command = new CancelOrder(id, OrderStatus.APPROVAL, "Customer declined the estimate");
        workflow.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.PHONE, "Customer"));
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.cancel.handle(command))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.stale"));
        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    @Test
    void cancellingNeedsAReason() {
        OrderId id = workflow.newOrder();

        assertThatThrownBy(() -> workflow.cancel.handle(new CancelOrder(id, OrderStatus.ACCEPTED, " ")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.cancel.reason"));
    }
}
