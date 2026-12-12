package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Permission;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.order.support.TestWorkflow;
import org.junit.jupiter.api.Test;

/** Only the front desk talks to the customer, so only it records their approval of the estimate. */
class EstimateApprovalPermissionScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void mechanicCannotApproveButTheFrontDeskCan() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 30_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        int published = workflow.events.published().size();

        workflow.session.switchTo(MECHANIC);
        var approval = new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Anna Petrova");

        assertThatThrownBy(() -> workflow.approveEstimate.handle(approval))
                .isInstanceOfSatisfying(AccessDeniedException.class, e -> {
                    assertThat(e.messageKey()).isEqualTo("access.denied");
                    assertThat(e.permission()).isEqualTo(Permission.ORDER_APPROVE_ESTIMATE);
                });
        assertThat(workflow.stored(id).status()).isEqualTo(APPROVAL);
        assertThat(workflow.stored(id).approval()).isEmpty();
        assertThat(workflow.events.published()).hasSize(published);

        workflow.session.switchTo(FRONT_DESK);
        workflow.approveEstimate.handle(approval);

        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        assertThat(workflow.stored(id).approval().orElseThrow().recordedBy()).isEqualTo(FRONT_DESK.userId());
    }
}
