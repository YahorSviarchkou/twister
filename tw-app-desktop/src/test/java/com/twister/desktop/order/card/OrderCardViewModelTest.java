package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class OrderCardViewModelTest {

    private static final FxMessages MESSAGES = new FxMessages(new StaticMessageSource(), Locale.US);

    private final TestWorkflow workflow = new TestWorkflow();
    private final DirectBackground background = new DirectBackground();
    private final OrderCardViewModel model = new OrderCardViewModel(
            workflow.openOrder,
            workflow.startDiagnosis,
            workflow.recordDiagnosis,
            workflow.submitEstimate,
            workflow.closeWithoutRepair,
            workflow.cancel,
            workflow.handOver,
            workflow.changeWorkItem,
            workflow.session,
            workflow.access,
            background,
            MESSAGES);

    @Test
    void frontDeskMayCancelANewOrderAndMoveItsDueDateButNotDiagnoseIt() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);

        model.open(id);

        assertThat(card().order().status()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(model.actions()).containsExactly(OrderAction.CANCEL);
        assertThat(model.mayChangeDueDateProperty().get()).isTrue();
        assertThat(model.mayDiagnoseProperty().get()).isFalse();
    }

    @Test
    void mechanicMayOnlyStartTheDiagnosisOfANewOrder() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);

        model.open(id);

        assertThat(model.actions()).containsExactly(OrderAction.START_DIAGNOSIS);
        assertThat(model.mayChangeDueDateProperty().get()).isFalse();
    }

    @Test
    void ownerMayDoBoth() {
        OrderId id = workflow.newOrder();

        model.open(id);

        assertThat(model.actions()).containsExactly(OrderAction.START_DIAGNOSIS, OrderAction.CANCEL);
        assertThat(model.mayChangeDueDateProperty().get()).isTrue();
    }

    @Test
    void mechanicStartsTheDiagnosisAndRecordsIt() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);

        model.startDiagnosis();

        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.mayDiagnoseProperty().get()).isTrue();
        assertThat(model.actions()).isEmpty();

        model.findingsProperty().set("Worn chain, the cassette is fine");
        model.feeProperty().set("12.50");
        model.recordDiagnosis();

        assertThat(card().diagnosis().findings()).isEqualTo("Worn chain, the cassette is fine");
        assertThat(card().diagnosis().fee()).isEqualTo(new Money(1250));
        assertThat(card().diagnosis().byName()).isEqualTo("Mechanic");
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.diagnosis.saved");
        assertThat(model.feeProperty().get()).isEqualTo("12.50");
        // With a diagnosis and no items, the vehicle can go back unrepaired.
        assertThat(model.actions()).containsExactly(OrderAction.CLOSE_WITHOUT_REPAIR);
    }

    @Test
    void aFeeThatIsNoAmountIsNotStored() {
        OrderId id = workflow.newOrder();
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        model.open(id);

        model.findingsProperty().set("Worn chain");
        model.feeProperty().set("twelve");
        model.recordDiagnosis();

        assertThat(model.errorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(card().diagnosis()).isNull();
    }

    @Test
    void aRefreshKeepsTheFindingsBeingTypedUntilTheStoredReportChanges() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain");

        model.findingsProperty().set("Worn chain and a bent");
        workflow.addItem(id, 1500);
        model.ordersChanged(Set.of(id));

        assertThat(card().items()).hasSize(1);
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain and a bent");
    }

    @Test
    void readsTheOrderAgainOnlyWhenItChanged() {
        OrderId id = workflow.diagnosedOrder();
        OrderId other = workflow.newOrder();
        model.open(id);
        workflow.addItem(id, 1500);

        model.ordersChanged(Set.of(other));
        assertThat(card().items()).isEmpty();

        model.ordersChanged(Set.of(other, id));
        assertThat(card().items()).hasSize(1);
        assertThat(card().order().estimateTotal()).isEqualTo(new Money(1500));
    }

    @Test
    void anEstimateBelowTheThresholdIsApprovedAtOnce() {
        workflow.approveWithoutCallBelow(100_00);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);
        assertThat(model.actions()).containsExactly(OrderAction.SUBMIT_ESTIMATE);

        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(OrderCardViewModel.approvedAutomatically(card())).isTrue();
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.estimate.approvedAutomatically");
        assertThat(model.mayDiagnoseProperty().get()).isFalse();
    }

    @Test
    void anEstimateAtTheThresholdWaitsForTheFrontDeskToRecordTheApproval() {
        workflow.approveWithoutCallBelow(50_00);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);

        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.APPROVAL);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.estimate.submitted");
        assertThat(model.actions()).isEmpty();

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.actions()).containsExactly(OrderAction.APPROVE_ESTIMATE, OrderAction.CANCEL);

        var dialog = new ApproveEstimateDialogViewModel(workflow.approveEstimate, background);
        dialog.prepare(card());
        assertThat(dialog.approvedByProperty().get()).isEqualTo("Ivanova Anna Petrovna");
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(50_00));
        assertThat(dialog.channels()).doesNotContain(ApprovalChannel.AUTOMATIC);
        dialog.approvedByProperty().set("Pavel, her husband");
        dialog.save();
        assertThat(dialog.savedProperty().get()).isTrue();
        model.approved();

        assertThat(card().order().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(card().approval().channel()).isEqualTo(ApprovalChannel.PHONE);
        assertThat(card().approval().approvedBy()).isEqualTo("Pavel, her husband");
        assertThat(OrderCardViewModel.approvedAutomatically(card())).isFalse();
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.estimate.approved");
    }

    @Test
    void anApprovalNeedsTheNameOfWhoApproved() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        var dialog = new ApproveEstimateDialogViewModel(workflow.approveEstimate, background);
        dialog.prepare(card());

        dialog.approvedByProperty().set(" ");
        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.approval.approvedBy");
    }

    @Test
    void mechanicTakesAnItemThroughTheWorkAndTheOrderFollows() {
        workflow.approveWithoutCallBelow(100_00);
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);
        assertThat(model.itemActions(onlyItem()))
                .containsExactly(WorkItemAction.START, WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL);

        later();
        model.changeItem(item, WorkItemAction.START);
        later();
        model.changeItem(item, WorkItemAction.WAIT_FOR_PARTS);

        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.WAITING_FOR_PARTS);
        assertThat(card().order().status()).isEqualTo(OrderStatus.WAITING_FOR_PARTS);

        later();
        model.changeItem(item, WorkItemAction.PARTS_ARRIVED);
        later();
        model.changeItem(item, WorkItemAction.FINISH);

        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.DONE);
        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(model.itemActions(onlyItem())).isEmpty();
        // The order became ready because the item was done: the order's step is the newest.
        assertThat(model.history())
                .first()
                .extracting(HistoryLine::ofOrder, HistoryLine::fromKey, HistoryLine::toKey, HistoryLine::byName)
                .containsExactly(true, "order.status.IN_PROGRESS", "order.status.READY", "Mechanic");
        assertThat(model.history().get(1))
                .extracting(HistoryLine::itemNumber, HistoryLine::fromKey, HistoryLine::toKey)
                .containsExactly(1, "workItem.status.IN_PROGRESS", "workItem.status.DONE");
        assertThat(model.history())
                .extracting(HistoryLine::toKey)
                .contains("order.status.ACCEPTED", "workItem.status.CREATED");
    }

    @Test
    void frontDeskSeesTheItemsButMayNotMoveThem() {
        workflow.approveWithoutCallBelow(100_00);
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);

        assertThat(model.itemActions(onlyItem())).isEmpty();

        model.changeItem(item, WorkItemAction.START);

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.CREATED);
    }

    @Test
    void cancellingNeedsAReasonThatTheHistoryKeeps() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        assertThat(model.actions()).contains(OrderAction.CANCEL);

        model.cancel(" ");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.cancel.reason");
        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);

        later();
        model.cancel("The customer will repair it himself");

        assertThat(card().order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.CANCELLED);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.cancelled");
        assertThat(model.actions()).isEmpty();
        assertThat(model.mayChangeDueDateProperty().get()).isFalse();
        assertThat(model.history())
                .first()
                .extracting(HistoryLine::toKey, HistoryLine::note, HistoryLine::byName)
                .containsExactly("order.status.CANCELLED", "The customer will repair it himself", "Front desk");
    }

    @Test
    void mechanicClosesWithoutRepairAndTheFrontDeskHandsTheVehicleOver() {
        OrderId id = workflow.diagnosedOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);

        model.closeWithoutRepair();

        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.closed");
        assertThat(model.actions()).isEmpty();

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.actions()).containsExactly(OrderAction.HAND_OVER);

        model.handOver();

        assertThat(card().order().status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.handedOver");
        assertThat(model.actions()).isEmpty();
    }

    @Test
    void frontDeskMovesTheDueDateButNotIntoThePast() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, background);
        dialog.prepare(id, card().order().dueDate());
        assertThat(dialog.dueDateProperty().get()).isEqualTo(TestWorkflow.DUE);

        dialog.dueDateProperty().set(TestWorkflow.TODAY.minusDays(1));
        dialog.save();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.dueDate.past");

        dialog.dueDateProperty().set(TestWorkflow.DUE.plusDays(3));
        dialog.save();
        model.dueDateChanged();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(card().order().dueDate()).isEqualTo(TestWorkflow.DUE.plusDays(3));
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.dueDate.changed");
    }

    @Test
    void anOverdueOrderIsMarked() {
        OrderId id = workflow.newOrder();
        workflow.clock.advance(Duration.ofDays(5));

        model.open(id);

        assertThat(card().order().overdue()).isTrue();
    }

    @Test
    void mechanicMayNotMoveTheDueDate() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, background);
        dialog.prepare(id, TestWorkflow.DUE);

        dialog.dueDateProperty().set(TestWorkflow.DUE.plusDays(1));
        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("access.denied");
    }

    @Test
    void anActionTheRolesDoNotAllowIsRefusedWithItsMessage() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);

        model.startDiagnosis();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(card().order().status()).isEqualTo(OrderStatus.ACCEPTED);
    }

    private OrderCard card() {
        return model.cardProperty().get();
    }

    private OrderCard.Item onlyItem() {
        assertThat(card().items()).hasSize(1);
        return card().items().getFirst();
    }

    // Each step of its own minute, so the history has an order beyond the one of the steps.
    private void later() {
        workflow.clock.advance(Duration.ofMinutes(1));
    }
}
