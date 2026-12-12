package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.CANCELLED;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The order follows its work items during the repair; there are no cascades between services any more. */
class RepairWorkScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private OrderId id;
    private WorkItemId first;
    private WorkItemId second;

    @BeforeEach
    void approvedOrderWithTwoJobs() {
        id = workflow.diagnosedOrder();
        first = workflow.addItem(id, 1_000);
        second = workflow.addItem(id, 2_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.MESSENGER, "Olga"));
    }

    @Test
    void partMissingAfterTheWorkStartedPutsTheOrderOnHold() {
        workflow.move(id, first, WorkItemAction.START);
        workflow.move(id, first, WorkItemAction.FINISH);
        workflow.move(id, second, WorkItemAction.START);

        workflow.move(id, second, WorkItemAction.WAIT_FOR_PARTS);
        assertThat(workflow.stored(id).status()).isEqualTo(WAITING_FOR_PARTS);

        workflow.move(id, second, WorkItemAction.PARTS_ARRIVED);
        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        workflow.move(id, second, WorkItemAction.FINISH);
        assertThat(workflow.stored(id).status()).isEqualTo(READY);
    }

    @Test
    void orderWorksOnWhileOnlySomeItemsWait() {
        workflow.move(id, first, WorkItemAction.WAIT_FOR_PARTS);

        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        workflow.move(id, second, WorkItemAction.START);
        workflow.move(id, second, WorkItemAction.FINISH);
        assertThat(workflow.stored(id).status()).isEqualTo(WAITING_FOR_PARTS);
    }

    @Test
    void cancellingTheLastWaitingItemFinishesTheOrder() {
        workflow.move(id, first, WorkItemAction.START);
        workflow.move(id, first, WorkItemAction.FINISH);
        workflow.move(id, second, WorkItemAction.WAIT_FOR_PARTS);

        workflow.move(id, second, WorkItemAction.CANCEL);

        assertThat(workflow.stored(id).status()).isEqualTo(READY);
    }

    @Test
    void cancellingDuringRepairKeepsTheWorkAlreadyDone() {
        workflow.move(id, first, WorkItemAction.START);
        workflow.move(id, first, WorkItemAction.FINISH);
        workflow.move(id, second, WorkItemAction.START);

        workflow.cancel.handle(new CancelOrder(id, IN_PROGRESS, "Customer took the bike away"));

        assertThat(workflow.stored(id).status()).isEqualTo(CANCELLED);
        assertThat(workflow.stored(id).item(first).status()).isEqualTo(WorkItemStatus.DONE);
        assertThat(workflow.stored(id).item(second).status()).isEqualTo(WorkItemStatus.CANCELLED);
    }

    @Test
    void readyOrderCannotBeCancelledOrReworked() {
        workflow.move(id, first, WorkItemAction.START);
        workflow.move(id, first, WorkItemAction.FINISH);
        workflow.move(id, second, WorkItemAction.START);
        workflow.move(id, second, WorkItemAction.FINISH);

        assertThatThrownBy(() -> workflow.cancel.handle(new CancelOrder(id, READY, "Changed mind")))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> workflow.move(id, first, WorkItemAction.CANCEL))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.items.locked"));
        assertThat(workflow.stored(id).status()).isEqualTo(READY);
    }
}
