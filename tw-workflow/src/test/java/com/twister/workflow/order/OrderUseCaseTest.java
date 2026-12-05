package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.order.support.InMemoryOrderRepository;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import org.junit.jupiter.api.Test;

/** What every order use case does around the aggregate: find the order, save it, publish only what was saved. */
class OrderUseCaseTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void unknownOrderIsReported() {
        OrderId unknown = OrderId.newId();

        assertThatThrownBy(() -> workflow.startDiagnosis.handle(new StartDiagnosis(unknown)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("order.notFound"));
    }

    @Test
    void rejectedActionChangesNothingAndPublishesNothing() {
        OrderId id = workflow.newOrder();
        int published = workflow.events.published().size();

        assertThatThrownBy(() -> workflow.handOver.handle(new HandOverOrder(id)))
                .isInstanceOf(DomainException.class);

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(workflow.events.published()).hasSize(published);
    }

    @Test
    void manualApprovalNeedsAPersonAndAManualChannel() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 1_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        assertThatThrownBy(() -> workflow.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.PHONE, "")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.approval.approvedBy"));
        assertThatThrownBy(() ->
                        workflow.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.AUTOMATIC, "System")))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.approval.channel"));
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.APPROVAL);
    }

    @Test
    void eventsOfAChangeThatFailedToSaveAreNotPublished() {
        var failing = new InMemoryOrderRepository() {
            boolean failSaves;

            @Override
            public void save(RepairOrder order) {
                if (failSaves) {
                    throw new StaleDataException("order", order.id());
                }
                super.save(order);
            }
        };
        var workflowOverFailingStore = new TestWorkflow(failing);
        OrderId id = workflowOverFailingStore.newOrder();
        int published = workflowOverFailingStore.events.published().size();
        failing.failSaves = true;

        assertThatThrownBy(() -> workflowOverFailingStore.startDiagnosis.handle(new StartDiagnosis(id)))
                .isInstanceOf(StaleDataException.class);

        assertThat(workflowOverFailingStore.events.published()).hasSize(published);
        assertThat(failing.get(id).status()).isEqualTo(OrderStatus.ACCEPTED);
    }

    @Test
    void orderChangedBySomeoneElseSinceLoadingIsNotOverwritten() {
        OrderId id = workflow.newOrder();
        RepairOrder loadedEarlier = workflow.orders.get(id);
        workflow.startDiagnosis.handle(new StartDiagnosis(id));

        assertThatThrownBy(() -> workflow.orders.save(loadedEarlier))
                .isInstanceOf(StaleDataException.class)
                .satisfies(
                        e -> assertThat(((StaleDataException) e).messageKey()).isEqualTo("order.stale"));
    }
}
