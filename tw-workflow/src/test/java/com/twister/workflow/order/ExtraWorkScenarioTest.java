package com.twister.workflow.order;

import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;
import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static com.twister.workflow.order.support.TestWorkflow.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.order.Approval;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ExtraWorkProposed;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.order.WorkItemStatusChanged;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ExtraWorkScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private OrderId id;
    private WorkItemId original;

    @BeforeEach
    void approvedEstimate() {
        workflow.approveWithoutCallBelow(1_000);
        id = workflow.diagnosedOrder();
        original = workflow.addItem(id, 3_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(FRONT_DESK);
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Olga"));
        workflow.session.switchTo(MECHANIC);
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {"IN_PROGRESS", "WAITING_FOR_PARTS"})
    void savingAStaleEstimateItemDuringRepairChangesNothing(OrderStatus status) {
        if (status == WAITING_FOR_PARTS) {
            workflow.move(id, original, WorkItemAction.WAIT_FOR_PARTS);
        }
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();
        var stale = new AddWorkItem(id, 2, new Money(600), List.of());

        assertThatThrownBy(() -> workflow.addWorkItem.handle(stale))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.items.locked"));

        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    @Test
    void staleItemCancellationDoesNotStoreChangesOrPublishEvents() {
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        var command = new ChangeWorkItemStatus(
                id,
                extra,
                WorkItemStatus.PROPOSED,
                WorkItemAction.CANCEL,
                workflow.stored(id).version());
        workflow.session.switchTo(FRONT_DESK);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Olga"));
        workflow.session.switchTo(MECHANIC);
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.changeWorkItem.handle(command))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.stale"));
        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    @Test
    void staleWorkActionDoesNotStoreChangesOrPublishEvents() {
        var command = new ChangeWorkItemStatus(
                id,
                original,
                WorkItemStatus.CREATED,
                WorkItemAction.START,
                workflow.stored(id).version());
        workflow.move(id, original, WorkItemAction.START);
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.changeWorkItem.handle(command))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.workItem.stale"));
        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    @Test
    void orderCancellationConfirmedBeforeExtraWorkWasApprovedIsRejected() {
        // The front desk opened the cancellation while the order was in progress, as it still is.
        var command = new CancelOrder(id, workflow.stored(id).version(), "Customer took the bike back");
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        workflow.session.switchTo(FRONT_DESK);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Olga"));
        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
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
    void customerApprovesExtraWorkAndTheMechanicFinishesTheOrder() {
        workflow.move(id, original, WorkItemAction.START);
        WorkItemId extra = addExtraWithParts(1_200, 200);
        workflow.session.switchTo(FRONT_DESK);

        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.MESSENGER, "Olga"));

        var approved = workflow.stored(id).item(extra);
        assertThat(approved.history())
                .extracting(StatusChange::to)
                .containsExactly(WorkItemStatus.PROPOSED, WorkItemStatus.CREATED);
        assertThat(approved.approval())
                .contains(new Approval(ApprovalChannel.MESSENGER, "Olga", new Money(1_600), FRONT_DESK.userId(), NOW));
        assertThat(workflow.events.published(WorkItemStatusChanged.class))
                .contains(new WorkItemStatusChanged(
                        id, extra, WorkItemStatus.PROPOSED, WorkItemStatus.CREATED, FRONT_DESK.userId(), NOW));

        workflow.session.switchTo(MECHANIC);
        workflow.move(id, original, WorkItemAction.FINISH);
        finish(extra);

        assertThat(workflow.stored(id).status()).isEqualTo(READY);
        assertThat(workflow.stored(id).estimateTotal()).isEqualTo(new Money(4_600));
    }

    @Test
    void finishingTheActiveWorkLeavesTheOrderInProgressUntilTheCustomerDeclines() {
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        assertThat(workflow.events.published(ExtraWorkProposed.class))
                .containsExactly(new ExtraWorkProposed(id, extra, new Money(1_200), NOW));
        assertThat(workflow.openOrder
                        .handle(new OpenOrder(id))
                        .items()
                        .getLast()
                        .actions())
                .containsExactly(WorkItemAction.CANCEL);

        finish(original);
        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        assertThat(workflow.stored(id).item(extra).status()).isEqualTo(WorkItemStatus.PROPOSED);

        workflow.session.switchTo(FRONT_DESK);
        workflow.declineExtraWork.handle(new DeclineExtraWork(id, extra, "Keep the existing part"));

        var order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(READY);
        assertThat(order.estimateTotal()).isEqualTo(new Money(3_000));
        assertThat(order.item(extra).status()).isEqualTo(WorkItemStatus.DECLINED);
        assertThat(order.item(extra).history().getLast().note()).isEqualTo("Keep the existing part");
        assertThat(order.item(extra).approval()).isEmpty();
        assertThat(workflow.events.published(WorkItemStatusChanged.class))
                .contains(new WorkItemStatusChanged(
                        id, extra, WorkItemStatus.PROPOSED, WorkItemStatus.DECLINED, FRONT_DESK.userId(), NOW));
    }

    @Test
    void withdrawingTheLastProposalMakesCompletedWorkReady() {
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        finish(original);

        workflow.move(id, extra, WorkItemAction.CANCEL);

        assertThat(workflow.stored(id).status()).isEqualTo(READY);
        assertThat(workflow.stored(id).item(extra).status()).isEqualTo(WorkItemStatus.CANCELLED);
    }

    @Test
    void removingTheLastWaitingItemLeavesTheOrderInProgressWithAProposal() {
        workflow.move(id, original, WorkItemAction.WAIT_FOR_PARTS);
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        assertThat(workflow.stored(id).status()).isEqualTo(WAITING_FOR_PARTS);

        workflow.move(id, original, WorkItemAction.CANCEL);

        var order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(IN_PROGRESS);
        assertThat(order.item(extra).status()).isEqualTo(WorkItemStatus.PROPOSED);
        assertThat(order.estimateTotal()).isEqualTo(Money.ZERO);
    }

    @Test
    void approvingExtraWorkWhileWaitingForPartsMovesTheOrderBackIntoProgress() {
        workflow.move(id, original, WorkItemAction.WAIT_FOR_PARTS);
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        workflow.session.switchTo(FRONT_DESK);

        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Olga"));

        assertThat(workflow.stored(id).status()).isEqualTo(IN_PROGRESS);
        assertThat(workflow.stored(id).item(original).status()).isEqualTo(WorkItemStatus.WAITING_FOR_PARTS);
    }

    @Test
    void thresholdUsesTheItemTotalAndAutoApprovalResumesAnOrderWaitingForParts() {
        workflow.move(id, original, WorkItemAction.WAIT_FOR_PARTS);

        WorkItemId below = addExtraWithParts(599, 200);
        WorkItemId at = addExtraWithParts(600, 200);

        var order = workflow.stored(id);
        assertThat(order.status()).isEqualTo(IN_PROGRESS);
        assertThat(order.estimateTotal()).isEqualTo(new Money(3_999));
        assertThat(order.item(below).history())
                .extracting(StatusChange::to)
                .containsExactly(WorkItemStatus.PROPOSED, WorkItemStatus.CREATED);
        assertThat(order.item(below).approval()).contains(Approval.automatic(new Money(999), MECHANIC.userId(), NOW));
        assertThat(order.item(at).status()).isEqualTo(WorkItemStatus.PROPOSED);
        assertThat(order.item(at).approval()).isEmpty();
        assertThat(workflow.events.published(ExtraWorkProposed.class))
                .containsExactly(new ExtraWorkProposed(id, at, new Money(1_000), NOW));
    }

    @Test
    void approvingOneProposalLeavesTheOtherPendingAtItsOwnPrice() {
        WorkItemId first = workflow.proposeExtraWork(id, 1_200);
        WorkItemId second = workflow.proposeExtraWork(id, 1_400);
        workflow.session.switchTo(FRONT_DESK);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, first, ApprovalChannel.PHONE, "Olga"));

        workflow.session.switchTo(MECHANIC);
        finish(original);
        finish(first);

        OrderCard card = workflow.openOrder.handle(new OpenOrder(id));
        assertThat(card.order().status()).isEqualTo(IN_PROGRESS);
        assertThat(card.order().estimateTotal()).isEqualTo(new Money(4_200));
        assertThat(card.items())
                .extracting(OrderCard.Item::id, OrderCard.Item::status, OrderCard.Item::total)
                .containsExactly(
                        tuple(original, WorkItemStatus.DONE, new Money(3_000)),
                        tuple(first, WorkItemStatus.DONE, new Money(1_200)),
                        tuple(second, WorkItemStatus.PROPOSED, new Money(1_400)));
        assertThat(card.items().get(1).approval().total()).isEqualTo(new Money(1_200));
        assertThat(card.items().getLast().approval()).isNull();
    }

    @ParameterizedTest
    @EnumSource(
            value = WorkItemAction.class,
            names = {"APPROVE", "DECLINE"})
    void genericWorkItemChangesCannotRecordACustomerDecision(WorkItemAction action) {
        WorkItemId extra = workflow.proposeExtraWork(id, 1_200);
        var before = workflow.stored(id).snapshot();
        var events = workflow.events.published();

        assertThatThrownBy(() -> workflow.move(id, extra, action))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("order.extraWork.useDecision"));

        assertThat(workflow.stored(id).snapshot()).isEqualTo(before);
        assertThat(workflow.events.published()).isEqualTo(events);
    }

    private WorkItemId addExtraWithParts(long labour, long partPrice) {
        return workflow.proposeExtraWork.handle(
                new ProposeExtraWork(id, 2, new Money(labour), List.of(new PartLine(42, 2, new Money(partPrice)))));
    }

    private void finish(WorkItemId item) {
        workflow.move(id, item, WorkItemAction.START);
        workflow.move(id, item, WorkItemAction.FINISH);
    }

    @Test
    void whatIsNoLongerOfferedCannotBeAddedFromAnOldList() {
        ServiceType chain = workflow.serviceTypes.save(
                ServiceType.builder().name("Chain").retired(true).build());
        ServiceType brakes =
                workflow.serviceTypes.save(ServiceType.builder().name("Brakes").build());
        Spare pads =
                workflow.spares.save(Spare.builder().name("Pads").retired(true).build());
        workflow.session.switchTo(SwitchableActor.OWNER);
        OrderId id = workflow.diagnosedOrder();
        List<PartLine> parts = List.of(new PartLine(pads.getId(), 1, new Money(100)));

        assertThatThrownBy(() ->
                        workflow.addWorkItem.handle(new AddWorkItem(id, chain.getId(), new Money(100), List.of())))
                .hasFieldOrPropertyWithValue("messageKey", "serviceType.retired");
        assertThatThrownBy(
                        () -> workflow.addWorkItem.handle(new AddWorkItem(id, brakes.getId(), new Money(100), parts)))
                .hasFieldOrPropertyWithValue("messageKey", "spare.retired");
        assertThatThrownBy(() -> workflow.proposeExtraWork.handle(
                        new ProposeExtraWork(id, chain.getId(), new Money(100), List.of())))
                .hasFieldOrPropertyWithValue("messageKey", "serviceType.retired");
        assertThat(workflow.stored(id).items()).isEmpty();

        workflow.addWorkItem.handle(new AddWorkItem(id, brakes.getId(), new Money(100), List.of()));
        assertThat(workflow.stored(id).items()).hasSize(1);
    }
}
