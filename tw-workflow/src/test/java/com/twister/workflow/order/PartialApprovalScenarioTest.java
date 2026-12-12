package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

class PartialApprovalScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void customerApprovesOnlyPartOfTheEstimate() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId wanted = workflow.addItem(id, 2_000);
        WorkItemId declined = workflow.addItem(id, 8_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        workflow.move(id, declined, WorkItemAction.CANCEL);
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.IN_PERSON, "Ivan Sidorov"));

        assertThat(workflow.stored(id).approval().orElseThrow().total()).isEqualTo(new Money(2_000));
        workflow.move(id, wanted, WorkItemAction.START);
        workflow.move(id, wanted, WorkItemAction.FINISH);
        assertThat(workflow.stored(id).status()).isEqualTo(READY);
        assertThat(workflow.stored(id).estimateTotal()).isEqualTo(new Money(2_000));
    }

    @Test
    void anApprovalOpenedBeforeAnItemWasCancelledDoesNotStoreChangesOrPublishEvents() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 2_000);
        WorkItemId declined = workflow.addItem(id, 5_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        // The approval dialog shows 70.00; the customer drops one job before the approval is saved.
        var approval = new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivan Sidorov");
        workflow.move(id, declined, WorkItemAction.CANCEL);
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.approveEstimate.handle(approval))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.stale"));
        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }
}
