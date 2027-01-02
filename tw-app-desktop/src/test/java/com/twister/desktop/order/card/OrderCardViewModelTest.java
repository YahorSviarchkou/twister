package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.ApproveExtraWork;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.DeclineExtraWork;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.stock.PartShortage;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;

class OrderCardViewModelTest {

    private static final FxMessages MESSAGES = new FxMessages(new StaticMessageSource(), Locale.US);

    private final TestWorkflow workflow = new TestWorkflow();
    private final DirectBackground background = new DirectBackground();
    private final OrderCardViewModel model = modelOn(background);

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
        assertThat(model.estimateBlockedProperty().get()).isTrue();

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
        assertThat(model.estimateBlockedProperty().get()).isTrue();

        // Who may not submit it is not shown the button either.
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.estimateBlockedProperty().get()).isFalse();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        workflow.addItem(id, 1500);
        model.reload();
        assertThat(model.estimateBlockedProperty().get()).isFalse();
        assertThat(model.actions()).contains(OrderAction.SUBMIT_ESTIMATE);
    }

    @Test
    void aFeeThatIsNoAmountIsNotStored() {
        OrderId id = workflow.newOrder();
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        model.open(id);

        model.findingsProperty().set("Worn chain");
        model.feeProperty().set("twelve");
        model.recordDiagnosis();

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(card().diagnosis()).isNull();
    }

    @Test
    void findingsThatAreTooLongAreRefusedAtTheirFieldAndStay() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Somebody else's report", Money.ZERO));
        String page = "x".repeat(4_001);

        model.findingsProperty().set(page);
        model.recordDiagnosis();

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.tooLong");
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.findingsProperty().get()).isEqualTo(page);
        assertThat(model.diagnosisBusyProperty().get()).isFalse();
    }

    @Test
    void aRefreshKeepsTheFindingsBeingTyped() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain");

        model.findingsProperty().set("Worn chain and a bent");
        workflow.addItem(id, 1500);
        model.ordersChanged(Set.of(id));

        assertThat(card().items()).hasSize(1);
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain and a bent");
    }

    /** Issue 218: the estimate went out with the stored fee while the card kept showing the typed one. */
    @Test
    void unsavedDiagnosisChangesStopTheStepsThatEndTheDiagnosis() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        model.feeProperty().set("30");

        model.closeWithoutRepair();

        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.feeProperty().get()).isEqualTo("30");

        workflow.addItem(id, 50_00);
        model.reload();
        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.feeProperty().get()).isEqualTo("30");
        assertThat(model.doneKeyProperty().get()).isNull();
    }

    @Test
    void unsavedDiagnosisChangesAreSavedBeforeTheOrderIsClosedWithoutRepair() {
        model.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.SAVE);
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        model.findingsProperty().set("The frame is cracked");
        model.feeProperty().set("30");

        model.closeWithoutRepair();

        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(card().diagnosis().findings()).isEqualTo("The frame is cracked");
        assertThat(card().diagnosis().fee()).isEqualTo(new Money(30_00));
        assertThat(model.feeProperty().get()).isEqualTo("30.00");
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.closed");
    }

    @Test
    void cancellingAsksAboutUnsavedDiagnosisChangesFirst() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        model.findingsProperty().set("The frame is cracked");
        List<Long> versions = new ArrayList<>();
        Runnable cancel = () -> versions.add(card().order().version());

        model.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.KEEP_EDITING);
        model.endDiagnosis(cancel);
        assertThat(versions).isEmpty();
        assertThat(model.findingsProperty().get()).isEqualTo("The frame is cracked");

        model.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.SAVE);
        model.endDiagnosis(cancel);
        assertThat(versions).containsExactly(workflow.stored(id).version());
        assertThat(card().diagnosis().findings()).isEqualTo("The frame is cracked");
    }

    @Test
    void discardedDiagnosisChangesDoNotStayOnTheCard() {
        model.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.DISCARD);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        model.open(id);
        model.findingsProperty().set("Worn chain and a bent");
        model.feeProperty().set("30");

        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.APPROVAL);
        assertThat(card().diagnosis().fee()).isEqualTo(new Money(5_00));
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain");
        assertThat(model.feeProperty().get()).isEqualTo("5.00");
    }

    @Test
    void aFeeThatCannotBeSavedKeepsTheOrderInTheDiagnosis() {
        model.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.SAVE);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        model.open(id);
        model.feeProperty().set("thirty");

        model.submitEstimate();

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.feeProperty().get()).isEqualTo("thirty");
    }

    @Test
    void theDiagnosisWaitsWhileItIsStoredAndNoSecondStepStarts() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        var held = new HeldBackground();
        var slow = modelOn(held);
        slow.whenDiagnosisUnsaved(() -> OrderCardViewModel.UnsavedDiagnosis.SAVE);
        slow.open(id);
        held.finishAll();
        slow.feeProperty().set("30");

        slow.recordDiagnosis();
        slow.submitEstimate();
        slow.recordDiagnosis();

        assertThat(held.waiting()).isOne();
        assertThat(slow.diagnosisBusyProperty().get()).isTrue();
        held.finishAll();
        assertThat(slow.diagnosisBusyProperty().get()).isFalse();
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.DIAGNOSIS);

        // Saving first keeps the fields waiting until the estimate is out.
        slow.feeProperty().set("40");
        slow.submitEstimate();
        held.finishNext();
        assertThat(slow.diagnosisBusyProperty().get()).isTrue();
        held.finishAll();
        assertThat(slow.diagnosisBusyProperty().get()).isFalse();
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.APPROVAL);
        assertThat(slow.cardProperty().get().diagnosis().fee()).isEqualTo(new Money(40_00));
    }

    @Test
    void whatIsTypedAfterASaveSurvivesTheRefreshItCaused() {
        OrderId id = workflow.diagnosedOrder();
        var held = new HeldBackground();
        var slow = modelOn(held);
        slow.open(id);
        held.finishAll();
        slow.feeProperty().set("30");
        slow.recordDiagnosis();
        // The change the save announces reads the card again before the save has answered.
        slow.reload();
        held.finishNext();

        slow.feeProperty().set("45");
        held.finishAll();

        assertThat(slow.feeProperty().get()).isEqualTo("45");
    }

    @Test
    void theDiagnosisCanBeEditedAgainAfterAnUnexpectedFailure() {
        OrderId id = workflow.diagnosedOrder();
        var failing = new FailingBackground();
        var broken = modelOn(failing);
        broken.open(id);

        broken.recordDiagnosis();

        assertThat(broken.diagnosisBusyProperty().get()).isFalse();
    }

    @Test
    void whatTheQuestionWasAboutIsKeptButNotSavedOverAReportRecordedMeanwhile() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        model.open(id);
        model.whenDiagnosisUnsaved(() -> {
            workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Worn chain", new Money(20_00)));
            model.reload();
            return OrderCardViewModel.UnsavedDiagnosis.SAVE;
        });
        model.feeProperty().set("30");

        model.submitEstimate();

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.changed");
        assertThat(model.feeProperty().get()).isEqualTo("30");
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(workflow.stored(id).diagnosis().orElseThrow().fee()).isEqualTo(new Money(20_00));
    }

    @Test
    void aReportOverANewerOneIsRefusedAndStaysInSightUntilTheOrderIsOpenedAgain() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Somebody else's report", Money.ZERO));
        model.findingsProperty().set("Worn chain and a bent hanger");

        model.recordDiagnosis();

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.changed");
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.diagnosisBusyProperty().get()).isFalse();
        // The news of the other report may come after the refusal, and another try is refused just the same.
        model.ordersChanged(Set.of(id));
        model.recordDiagnosis();
        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.changed");
        assertThat(model.findingsProperty().get()).isEqualTo("Worn chain and a bent hanger");
        assertThat(workflow.stored(id).diagnosis().orElseThrow().findings()).isEqualTo("Somebody else's report");

        model.open(id);
        assertThat(model.diagnosisErrorKeyProperty().get()).isNull();
        assertThat(model.findingsProperty().get()).isEqualTo("Somebody else's report");
        model.findingsProperty().set("Somebody else's report, and a bent hanger");
        model.recordDiagnosis();
        assertThat(card().diagnosis().findings()).isEqualTo("Somebody else's report, and a bent hanger");
    }

    @Test
    void aReportThatArrivesWhileTypingIsAnnouncedAndLeavesTheTyping() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        model.feeProperty().set("30");
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Somebody else's report", Money.ZERO));

        model.ordersChanged(Set.of(id));

        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.changed");
        assertThat(model.feeProperty().get()).isEqualTo("30");
        // A check of the typing in between does not make the next save pass.
        model.findingsProperty().set("x".repeat(4_001));
        model.recordDiagnosis();
        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.tooLong");
        model.ordersChanged(Set.of(id));
        model.findingsProperty().set("Worn chain");
        model.recordDiagnosis();
        assertThat(model.diagnosisErrorKeyProperty().get()).isEqualTo("order.diagnosis.changed");
        assertThat(model.feeProperty().get()).isEqualTo("30");

        // Back from another screen.
        model.reload();
        assertThat(model.diagnosisErrorKeyProperty().get()).isNull();
        assertThat(model.findingsProperty().get()).isEqualTo("Somebody else's report");
    }

    @Test
    void aReportThatArrivesWhileNothingIsTypedIsShown() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Somebody else's report", Money.ZERO));

        model.ordersChanged(Set.of(id));

        assertThat(model.diagnosisErrorKeyProperty().get()).isNull();
        assertThat(model.findingsProperty().get()).isEqualTo("Somebody else's report");
        model.feeProperty().set("30");
        model.recordDiagnosis();
        assertThat(card().diagnosis().fee()).isEqualTo(new Money(30_00));
    }

    /** Anything else on the order may change while the mechanic types. */
    @Test
    void aReportIsSavedAfterTheOrderChangedOtherwise() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        model.findingsProperty().set("Worn chain and a bent hanger");
        workflow.addItem(id, 1500);

        model.recordDiagnosis();

        assertThat(card().diagnosis().findings()).isEqualTo("Worn chain and a bent hanger");
    }

    @Test
    void aRefusedStepKeepsTheTypingThatWouldHaveBeenDiscarded() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId only = workflow.addItem(id, 50_00);
        model.open(id);
        model.whenDiagnosisUnsaved(() -> {
            workflow.move(id, only, WorkItemAction.CANCEL);
            return OrderCardViewModel.UnsavedDiagnosis.DISCARD;
        });
        model.feeProperty().set("30");

        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.errorKeyProperty().get()).isNotNull();
        assertThat(model.feeProperty().get()).isEqualTo("30");
    }

    @Test
    void theSameFeeTypedDifferentlyIsNoChange() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        model.open(id);
        model.findingsProperty().set("Worn chain ");
        model.feeProperty().set("5");

        model.submitEstimate();

        assertThat(card().order().status()).isEqualTo(OrderStatus.APPROVAL);
    }

    @Test
    void onceSomeoneElseEndsTheDiagnosisTheCardShowsTheStoredReport() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        model.open(id);
        model.feeProperty().set("30");
        workflow.submitEstimate.handle(new SubmitEstimate(id));

        model.ordersChanged(Set.of(id));

        assertThat(model.mayDiagnoseProperty().get()).isFalse();
        assertThat(model.feeProperty().get()).isEqualTo("5.00");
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
        assertThat(model.actions()).containsExactly(OrderAction.RETURN_TO_DIAGNOSIS);

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.actions())
                .containsExactly(
                        OrderAction.RETURN_TO_DIAGNOSIS,
                        OrderAction.DECLINE_ESTIMATE,
                        OrderAction.APPROVE_ESTIMATE,
                        OrderAction.CANCEL);

        var dialog = approveDialog();
        dialog.prepare(card());
        assertThat(dialog.extraWorkProperty().get()).isNull();
        assertThat(dialog.approvedByProperty().get()).isEqualTo("Ivanova Anna Petrovna");
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(50_00));
        assertThat(dialog.channels())
                .containsExactly(ApprovalChannel.IN_PERSON, ApprovalChannel.PHONE, ApprovalChannel.MESSENGER);
        assertThat(dialog.channelProperty().get()).isNull();
        dialog.save();
        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("approveDialog.channel.missing");
        assertThat(workflow.stored(id).approval()).isEmpty();

        dialog.channelProperty().set(ApprovalChannel.PHONE);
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
    void theApprovalListsTheItemsInTheTotalAndShowsTheDiagnosisFeeSeparately() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId first = workflow.addItem(id, 50_00);
        WorkItemId cancelled = workflow.addItem(id, 20_00);
        WorkItemId second = workflow.addItem(id, 30_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.move(id, cancelled, WorkItemAction.CANCEL);
        model.open(id);
        var dialog = approveDialog();

        dialog.prepare(card());

        List<OrderCard.Item> listed = dialog.itemsProperty().get();
        assertThat(listed).containsExactly(item(first), item(second));
        Money listedTotal = listed.stream().map(OrderCard.Item::total).reduce(Money.ZERO, Money::plus);
        assertThat(dialog.totalProperty().get()).isEqualTo(listedTotal).isEqualTo(new Money(80_00));
        assertThat(dialog.feeProperty().get()).isEqualTo(new Money(5_00));
    }

    @Test
    void theApprovalOmitsTheFeeWhenThereIsNoDiagnosisOrItsFeeIsZero() {
        var dialog = approveDialog();
        dialog.prepare(card(workflow.newOrder()));
        assertThat(dialog.feeProperty().get()).isNull();

        OrderId id = workflow.diagnosedOrder();
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Worn chain", Money.ZERO));
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        dialog.prepare(card(id));
        assertThat(dialog.feeProperty().get()).isNull();
    }

    @Test
    void anApprovalNeedsTheNameOfWhoApproved() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        var dialog = approveDialog();
        dialog.prepare(card());

        dialog.channelProperty().set(ApprovalChannel.PHONE);
        dialog.approvedByProperty().set(" ");
        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.approval.approvedBy");
    }

    @Test
    void mechanicTakesAnItemThroughTheWorkAndTheOrderFollows() {
        workflow.approveWithoutCallBelow(100_00);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);
        assertThat(model.itemActions(onlyItem()))
                .containsExactly(WorkItemAction.START, WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL);

        later();
        model.changeItem(onlyItem(), WorkItemAction.START, card().order().version());
        later();
        model.changeItem(
                onlyItem(), WorkItemAction.WAIT_FOR_PARTS, card().order().version());

        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.WAITING_FOR_PARTS);
        assertThat(card().order().status()).isEqualTo(OrderStatus.WAITING_FOR_PARTS);

        later();
        model.changeItem(
                onlyItem(), WorkItemAction.PARTS_ARRIVED, card().order().version());
        later();
        model.changeItem(onlyItem(), WorkItemAction.FINISH, card().order().version());

        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.DONE);
        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(model.itemActions(onlyItem())).containsExactly(WorkItemAction.REOPEN);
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
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);

        assertThat(model.itemActions(onlyItem())).isEmpty();

        model.changeItem(onlyItem(), WorkItemAction.START, card().order().version());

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

        model.cancel(card().order().version(), " ");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.cancel.reason");
        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);

        later();
        model.cancel(card().order().version(), "The customer will repair it himself");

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
    void aDeclinedEstimateLeavesTheVehicleToBeHandedOver() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        assertThat(model.actions())
                .containsExactly(
                        OrderAction.RETURN_TO_DIAGNOSIS,
                        OrderAction.DECLINE_ESTIMATE,
                        OrderAction.APPROVE_ESTIMATE,
                        OrderAction.CANCEL);

        later();
        model.declineEstimate(card().order().version(), "Too expensive");

        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.CANCELLED);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.closed");
        assertThat(model.actions()).containsExactly(OrderAction.RETURN_TO_DIAGNOSIS, OrderAction.HAND_OVER);

        later();
        model.returnToDiagnosis(card().order().version(), "Agreed after all");

        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.returnedToDiagnosis");
        assertThat(model.history().getFirst().note()).isEqualTo("Agreed after all");
    }

    @Test
    void finishingWorkWithTooFewPartsInStockWarnsEachTime() {
        long cable = workflow.spares
                .save(Spare.builder().name("Cable").warehouseQuantity(1).build())
                .getId();
        OrderId id = workflow.diagnosedOrder();
        workflow.addWorkItem.handle(
                new AddWorkItem(id, 1, new Money(50_00), List.of(new PartLine(cable, 2, new Money(500)))));
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Anna"));
        model.open(id);
        List<OrderCardViewModel.Shortage> warned = new ArrayList<>();
        model.shortageProperty().addListener((observable, before, now) -> {
            if (now != null) {
                warned.add(now);
            }
        });
        var shortage =
                new OrderCardViewModel.Shortage(workflow.stored(id).number(), List.of(new PartShortage("Cable", 2, 1)));

        model.changeItem(onlyItem(), WorkItemAction.START, card().order().version());
        assertThat(warned).isEmpty();
        model.changeItem(onlyItem(), WorkItemAction.FINISH, card().order().version());

        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.DONE);
        assertThat(warned).containsExactly(shortage);

        model.reopenItem(OrderCardViewModel.ShownItem.on(card(), onlyItem()), "Still squeaks");
        model.changeItem(onlyItem(), WorkItemAction.FINISH, card().order().version());
        assertThat(warned).containsExactly(shortage, shortage);
    }

    @Test
    void aFinishedItemGoesBackToWorkFromItsMenuWithAReason() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId item = workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Anna"));
        workflow.move(id, item, WorkItemAction.START);
        workflow.move(id, item, WorkItemAction.FINISH);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        assertThat(model.itemActions(onlyItem())).isEmpty();
        assertThat(model.actions()).containsExactly(OrderAction.HAND_OVER);

        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.reload();
        assertThat(model.itemControls(onlyItem()))
                .isEqualTo(new OrderCardViewModel.ItemControls(false, null, List.of(WorkItemAction.REOPEN)));
        later();
        model.reopenItem(OrderCardViewModel.ShownItem.on(card(), onlyItem()), "Still squeaks");

        assertThat(card().order().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.IN_PROGRESS);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.item.reopened");
        assertThat(model.history()).extracting(HistoryLine::note).contains("Still squeaks");
    }

    @Test
    void aMechanicDoesNotDeclineTheEstimateForTheCustomer() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.session.switchTo(SwitchableActor.MECHANIC);

        model.open(id);

        assertThat(model.actions()).containsExactly(OrderAction.RETURN_TO_DIAGNOSIS);
    }

    @Test
    void staleOrderCancellationShowsTheMessageAndReloadsTheCard() {
        OrderId id = workflow.newOrder();
        model.open(id);
        long shown = card().order().version();
        workflow.startDiagnosis.handle(new StartDiagnosis(id));

        model.cancel(shown, "Customer changed their mind");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(card().order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.DIAGNOSIS);
    }

    @Test
    void anOrderCancellationConfirmedBeforeExtraWorkWasApprovedIsRefused() {
        OrderId id = inRepair();
        model.open(id);
        long shown = card().order().version();
        WorkItemId extra = workflow.proposeExtraWork(id, 20_00);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Ivanova"));

        model.cancel(shown, "Customer took the bike back");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(item(extra).status()).isEqualTo(WorkItemStatus.CREATED);
    }

    @Test
    void mechanicClosesWithoutRepairAndTheFrontDeskHandsTheVehicleOver() {
        OrderId id = workflow.diagnosedOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);

        model.closeWithoutRepair();

        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.closed");
        assertThat(model.actions()).containsExactly(OrderAction.RETURN_TO_DIAGNOSIS);

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.actions()).containsExactly(OrderAction.RETURN_TO_DIAGNOSIS, OrderAction.HAND_OVER);

        workflow.handOver(id);
        model.handedOver();

        assertThat(card().order().status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.handedOver");
        assertThat(model.actions()).isEmpty();
    }

    @Test
    void withoutADateTheDueDateStaysAndTheDialogSaysWhy() {
        OrderId id = workflow.newOrder();
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, background);
        dialog.prepare(id, TestWorkflow.DUE);
        dialog.dueDateProperty().set(null);

        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.dueDate.missing");

        // Text that is no date was refused already, with the better message.
        dialog.errorKeyProperty().set(DateFields.UNREADABLE);
        dialog.save();

        assertThat(dialog.errorKeyProperty().get()).isEqualTo(DateFields.UNREADABLE);
        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(TestWorkflow.DUE);
    }

    @Test
    void frontDeskMovesTheDueDateButNotIntoThePast() {
        OrderId id = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, background);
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
    void aDateMovedMeanwhileKeepsTheChosenOneAndTheNextTryMovesFromTheStoredOne() {
        OrderId id = workflow.newOrder();
        model.open(id);
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, background);
        dialog.prepare(id, card().order().dueDate());
        dialog.whenChangedMeanwhile(() -> model.changedMeanwhile(id));
        LocalDate theirs = TestWorkflow.DUE.plusDays(2);
        workflow.changeDueDate.handle(new ChangeDueDate(id, TestWorkflow.DUE, theirs));
        LocalDate mine = TestWorkflow.DUE.plusDays(5);
        dialog.dueDateProperty().set(mine);

        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.dueDate.changed");
        assertThat(dialog.dueDateProperty().get()).isEqualTo(mine);
        assertThat(dialog.storedDueDateProperty().get()).isEqualTo(theirs);
        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(theirs);
        assertThat(card().order().dueDate()).isEqualTo(theirs);
        assertThat(model.errorKeyProperty().get()).isNull();

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(mine);
    }

    @Test
    void theStoredDateIsSentOnlyOnceTheDialogShowsIt() {
        OrderId id = workflow.newOrder();
        model.open(id);
        var held = new HeldBackground();
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, held);
        dialog.prepare(id, card().order().dueDate());
        assertThat(dialog.storedDueDateProperty().get()).isNull();
        LocalDate theirs = TestWorkflow.DUE.plusDays(2);
        workflow.changeDueDate.handle(new ChangeDueDate(id, TestWorkflow.DUE, theirs));
        LocalDate mine = TestWorkflow.DUE.plusDays(5);
        dialog.dueDateProperty().set(mine);

        dialog.save();
        held.finishNext();

        // The refusal is in, the stored date is still being read: nothing is shown and saving waits.
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.dueDate.changed");
        assertThat(dialog.storedDueDateProperty().get()).isNull();
        assertThat(dialog.busyProperty().get()).isTrue();
        dialog.save();
        assertThat(held.waiting()).isOne();

        // Someone moves it again before the read: the dialog shows what it read and moves from that.
        LocalDate later = TestWorkflow.DUE.plusDays(3);
        workflow.changeDueDate.handle(new ChangeDueDate(id, theirs, later));
        held.finishAll();

        assertThat(dialog.storedDueDateProperty().get()).isEqualTo(later);
        assertThat(dialog.dueDateProperty().get()).isEqualTo(mine);
        dialog.save();
        held.finishAll();
        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(mine);
    }

    @Test
    void anApprovalOpenedBeforeAnItemWasCancelledShowsTheStoredEstimateAndKeepsTheInput() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId kept = workflow.addItem(id, 50_00);
        WorkItemId dropped = workflow.addItem(id, 20_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        var dialog = approveDialog();
        List<String> refreshed = new ArrayList<>();
        dialog.whenChangedMeanwhile(() -> {
            refreshed.add("card");
            model.changedMeanwhile(id);
        });
        dialog.prepare(card());
        assertThat(dialog.itemsProperty().get()).containsExactly(item(kept), item(dropped));
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(70_00));
        dialog.channelProperty().set(ApprovalChannel.IN_PERSON);
        dialog.approvedByProperty().set("Pavel, her husband");
        workflow.move(id, dropped, WorkItemAction.CANCEL);

        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(dialog.itemsProperty().get()).containsExactly(item(kept));
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(50_00));
        assertThat(dialog.channelProperty().get()).isEqualTo(ApprovalChannel.IN_PERSON);
        assertThat(dialog.approvedByProperty().get()).isEqualTo("Pavel, her husband");
        assertThat(refreshed).containsExactly("card");
        assertThat(workflow.stored(id).approval()).isEmpty();
        assertThat(card().order().estimateTotal()).isEqualTo(new Money(50_00));

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(workflow.stored(id).approval().orElseThrow().total()).isEqualTo(new Money(50_00));
    }

    @Test
    void anApprovalThatFailsUnexpectedlyLetsThePersonTryAgainOrLeave() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        var dialog = new ApproveEstimateDialogViewModel(
                workflow.approveEstimate, workflow.approveExtraWork, workflow.openOrder, new BreakingBackground(1));
        dialog.prepare(card());
        dialog.channelProperty().set(ApprovalChannel.PHONE);

        dialog.save();

        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(workflow.stored(id).approval()).isEmpty();

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
    }

    @Test
    void aFailedReadOfTheChangedEstimateFreesTheWindowAndTheNextTryReadsAgainBeforeApproving() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId kept = workflow.addItem(id, 50_00);
        WorkItemId dropped = workflow.addItem(id, 20_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        // The first try is refused as stale and the read of the stored estimate after it fails.
        var dialog = new ApproveEstimateDialogViewModel(
                workflow.approveEstimate, workflow.approveExtraWork, workflow.openOrder, new BreakingBackground(2));
        List<String> refreshed = new ArrayList<>();
        dialog.whenChangedMeanwhile(() -> refreshed.add("card"));
        dialog.prepare(card());
        dialog.channelProperty().set(ApprovalChannel.IN_PERSON);
        workflow.move(id, dropped, WorkItemAction.CANCEL);

        dialog.save();

        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(dialog.itemsProperty().get()).hasSize(2);
        assertThat(refreshed).isEmpty();
        assertThat(workflow.stored(id).approval()).isEmpty();

        // The window still holds the old version: the next try is refused again and shows the stored estimate.
        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.itemsProperty().get()).containsExactly(item(kept));
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(50_00));
        assertThat(refreshed).containsExactly("card");
        assertThat(workflow.stored(id).approval()).isEmpty();

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(workflow.stored(id).approval().orElseThrow().total()).isEqualTo(new Money(50_00));
    }

    @Test
    void anItemMenuActsWithTheVersionOfTheCardItWasRenderedFrom() {
        OrderId id = inRepair();
        WorkItemId extra = workflow.proposeExtraWork(id, 20_00);
        model.open(id);
        var rendered = OrderCardViewModel.ShownItem.on(card(), item(extra));
        // The customer approves it elsewhere; the card refreshes while the old menu stays open.
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Ivanova"));
        model.ordersChanged(Set.of(id));
        assertThat(card().order().version()).isGreaterThan(rendered.version());

        model.changeItem(rendered, WorkItemAction.CANCEL);

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(item(extra).status()).isEqualTo(WorkItemStatus.CREATED);

        model.changeItem(OrderCardViewModel.ShownItem.on(card(), item(extra)), WorkItemAction.CANCEL);

        assertThat(item(extra).status()).isEqualTo(WorkItemStatus.CANCELLED);
    }

    @Test
    void anItemMenuOfAnotherOrderDoesNothing() {
        OrderId other = inRepair();
        model.open(other);
        var rendered = OrderCardViewModel.ShownItem.on(card(), onlyItem());
        OrderId id = inRepair();
        model.open(id);

        model.changeItem(rendered, WorkItemAction.START);

        assertThat(workflow.stored(other).items().getFirst().status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(onlyItem().status()).isEqualTo(WorkItemStatus.CREATED);
    }

    @Test
    void aStatusChangeDoesNotHoldUpTheDueDateDialog() {
        OrderId id = workflow.newOrder();
        model.open(id);
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, background);
        dialog.prepare(id, card().order().dueDate());
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        dialog.dueDateProperty().set(TestWorkflow.DUE.plusDays(1));

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(workflow.stored(id).dueDate()).isEqualTo(TestWorkflow.DUE.plusDays(1));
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
        var dialog = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, background);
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

    @Test
    void theMechanicAddsEstimateJobsInTheDiagnosisAndProposesExtraWorkInTheRepair() {
        OrderId fresh = workflow.newOrder();
        OrderId diagnosed = workflow.diagnosedOrder();
        OrderId repaired = inRepair();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(fresh);
        assertThat(model.itemModeProperty().get()).isNull();

        model.open(diagnosed);
        assertThat(model.itemModeProperty().get()).isEqualTo(WorkItemDialogViewModel.Mode.ESTIMATE);
        assertThat(OrderCardViewModel.itemDialogTitleKey(
                        model.itemModeProperty().get()))
                .isEqualTo("workItemDialog.title");

        model.open(repaired);
        assertThat(model.itemModeProperty().get()).isEqualTo(WorkItemDialogViewModel.Mode.EXTRA_WORK);
        assertThat(OrderCardViewModel.itemDialogTitleKey(
                        model.itemModeProperty().get()))
                .isEqualTo("workItemDialog.extraWork.title");
        assertThat(model.mayDiagnoseProperty().get()).isFalse();

        // Waiting for parts is still the repair.
        workflow.move(repaired, onlyItem().id(), WorkItemAction.WAIT_FOR_PARTS);
        model.reload();
        assertThat(card().order().status()).isEqualTo(OrderStatus.WAITING_FOR_PARTS);
        assertThat(model.itemModeProperty().get()).isEqualTo(WorkItemDialogViewModel.Mode.EXTRA_WORK);

        workflow.move(repaired, onlyItem().id(), WorkItemAction.PARTS_ARRIVED);
        workflow.move(repaired, onlyItem().id(), WorkItemAction.FINISH);
        model.reload();
        assertThat(card().order().status()).isEqualTo(OrderStatus.READY);
        assertThat(model.itemModeProperty().get()).isNull();
    }

    @Test
    void theFrontDeskProposesNoWork() {
        OrderId id = inRepair();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);

        model.open(id);

        assertThat(model.itemModeProperty().get()).isNull();
    }

    @Test
    void proposedExtraWorkWaitsForTheCustomerAndTheCardSaysSo() {
        OrderId id = inRepair();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);
        assertThat(model.pendingProposalsProperty().get()).isZero();

        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        model.extraWorkProposed(proposed);

        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.extraWork.sent");
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.PROPOSED);
        assertThat(OrderCardViewModel.approvedAutomatically(item(proposed))).isFalse();
        assertThat(model.pendingProposalsProperty().get()).isOne();
        assertThat(card().order().pendingProposals()).isOne();
        // The mechanic may withdraw the proposal, but only the front desk decides for the customer.
        assertThat(model.itemActions(item(proposed))).containsExactly(WorkItemAction.CANCEL);
        assertThat(model.mayDecide(item(proposed))).isFalse();
    }

    @Test
    void staleItemCancellationShowsTheMessageAndReloadsTheCard() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        model.open(id);
        OrderCard.Item shown = item(proposed);
        long version = card().order().version();
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, proposed, ApprovalChannel.PHONE, "Ivanova"));

        model.changeItem(shown, WorkItemAction.CANCEL, version);

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(model.pendingProposalsProperty().get()).isZero();
    }

    @Test
    void anItemCancellationConfirmedDuringApprovalIsRefusedOnceTheEstimateIsApproved() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId brakes = workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        model.open(id);
        assertThat(card().order().status()).isEqualTo(OrderStatus.APPROVAL);
        OrderCard.Item shown = item(brakes);
        long version = card().order().version();
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));

        model.changeItem(shown, WorkItemAction.CANCEL, version);

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(card().order().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(item(brakes).status()).isEqualTo(WorkItemStatus.CREATED);
    }

    @Test
    void extraWorkBelowTheThresholdIsApprovedAtOnceAndTheCardSaysSo() {
        OrderId id = inRepair();
        workflow.approveWithoutCallBelow(100_00);
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);

        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        model.extraWorkProposed(proposed);

        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.extraWork.approvedAutomatically");
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(OrderCardViewModel.approvedAutomatically(item(proposed))).isTrue();
        assertThat(model.pendingProposalsProperty().get()).isZero();

        // Told by the stored approval, also once the work on it started.
        workflow.move(id, proposed, WorkItemAction.START);
        model.reload();
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.IN_PROGRESS);
        assertThat(OrderCardViewModel.approvedAutomatically(item(proposed))).isTrue();
    }

    @Test
    void approvedExtraWorkAddsToTheTotalBesideTheApprovedEstimate() {
        OrderId id = workflow.diagnosedOrder();
        WorkItemId estimated = workflow.addItem(id, 50_00);
        model.open(id);
        assertThat(OrderCardViewModel.amounts(card()))
                .isEqualTo(new OrderCardViewModel.Amounts(new Money(50_00), null, new Money(50_00)));

        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));
        WorkItemId pending = workflow.proposeExtraWork(id, 20_00);
        WorkItemId declined = workflow.proposeExtraWork(id, 40_00);
        workflow.declineExtraWork.handle(new DeclineExtraWork(id, declined, null));
        model.reload();

        assertThat(OrderCardViewModel.isExtraWork(item(estimated))).isFalse();
        assertThat(OrderCardViewModel.isExtraWork(item(pending))).isTrue();
        assertThat(OrderCardViewModel.estimateItems(card()))
                .extracting(OrderCard.Item::id)
                .containsExactly(estimated);
        // Nothing was added to the repair yet.
        assertThat(OrderCardViewModel.amounts(card()))
                .isEqualTo(new OrderCardViewModel.Amounts(new Money(50_00), null, new Money(50_00)));

        WorkItemId approved = workflow.proposeExtraWork(id, 30_00);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, approved, ApprovalChannel.PHONE, "Ivanova"));
        model.reload();

        assertThat(item(approved).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(OrderCardViewModel.isExtraWork(item(approved))).isTrue();
        assertThat(OrderCardViewModel.estimateItems(card()))
                .extracting(OrderCard.Item::id)
                .containsExactly(estimated);
        assertThat(OrderCardViewModel.amounts(card()))
                .isEqualTo(new OrderCardViewModel.Amounts(new Money(80_00), new Money(50_00), new Money(50_00)));
    }

    /** Issue 220: the card kept asking for the approved amount after a job was cancelled. */
    @Test
    void aCancelledJobLeavesTheTotalAsInTheOrdersTable() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 60_00);
        WorkItemId cancelled = workflow.addItem(id, 40_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));

        workflow.move(id, cancelled, WorkItemAction.CANCEL);
        model.open(id);

        var amounts = OrderCardViewModel.amounts(card());
        assertThat(amounts)
                .isEqualTo(new OrderCardViewModel.Amounts(new Money(60_00), new Money(100_00), new Money(60_00)));
        assertThat(amounts.total()).isEqualTo(card().order().estimateTotal());

        // Extra work makes the sums equal again; the estimate alone is still smaller.
        WorkItemId extra = workflow.proposeExtraWork(id, 40_00);
        workflow.approveExtraWork.handle(new ApproveExtraWork(id, extra, ApprovalChannel.PHONE, "Ivanova"));
        model.reload();
        assertThat(OrderCardViewModel.amounts(card()))
                .isEqualTo(new OrderCardViewModel.Amounts(new Money(100_00), null, new Money(60_00)));
    }

    @Test
    void theDecisionDialogsStoreOnceAndTellTheCardWhenDone() {
        OrderId id = inRepair();
        WorkItemId first = workflow.proposeExtraWork(id, 20_00);
        WorkItemId second = workflow.proposeExtraWork(id, 30_00);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        var held = new HeldBackground();
        List<String> told = new ArrayList<>();

        var approve = new ApproveEstimateDialogViewModel(
                workflow.approveEstimate, workflow.approveExtraWork, workflow.openOrder, held);
        approve.savedProperty().addListener(saved -> told.add("approved"));
        approve.prepareExtraWork(card(), item(first));
        approve.channelProperty().set(ApprovalChannel.PHONE);
        approve.save();
        approve.save();
        assertThat(held.waiting()).isOne();
        assertThat(approve.busyProperty().get()).isTrue();
        held.finishAll();
        assertThat(approve.busyProperty().get()).isFalse();
        approve.save();
        assertThat(held.waiting()).isZero();

        var decline = new DeclineExtraWorkDialogViewModel(workflow.declineExtraWork, held);
        decline.savedProperty().addListener(saved -> told.add("declined"));
        decline.prepare(id, item(second));
        decline.save();
        decline.save();
        assertThat(held.waiting()).isOne();
        assertThat(decline.busyProperty().get()).isTrue();
        held.finishAll();
        assertThat(decline.busyProperty().get()).isFalse();

        assertThat(told).containsExactly("approved", "declined");
        model.reload();
        assertThat(item(first).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(item(second).status()).isEqualTo(WorkItemStatus.DECLINED);
    }

    @Test
    void onlyProposedItemsInTheRepairOfferTheCustomersDecisionToThoseWhoRecordIt() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        WorkItemId estimated = card(id).items().getFirst().id();

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        assertThat(model.mayDecide(item(proposed))).isTrue();
        assertThat(model.mayDecide(item(estimated))).isFalse();
        assertThat(model.itemActions(item(proposed))).isEmpty();

        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.reload();
        assertThat(model.mayDecide(item(proposed))).isFalse();

        workflow.session.switchTo(SwitchableActor.OWNER);
        model.reload();
        assertThat(model.mayDecide(item(proposed))).isTrue();
    }

    @Test
    void theFrontDeskRecordsThatTheCustomerApprovedExtraWork() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        var dialog = approveDialog();

        dialog.prepareExtraWork(card(), item(proposed));

        assertThat(dialog.extraWorkProperty().get()).isEqualTo(item(proposed));
        assertThat(dialog.itemsProperty().get()).containsExactly(item(proposed));
        assertThat(dialog.totalProperty().get()).isEqualTo(new Money(20_00));
        assertThat(card().diagnosis().fee()).isNotEqualTo(Money.ZERO);
        assertThat(dialog.feeProperty().get()).isNull();
        assertThat(dialog.approvedByProperty().get()).isEqualTo("Ivanova Anna Petrovna");
        assertThat(dialog.channelProperty().get()).isNull();

        dialog.save();
        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("approveDialog.channel.missing");
        assertThat(workflow.stored(id).item(proposed).status()).isEqualTo(WorkItemStatus.PROPOSED);

        dialog.channelProperty().set(ApprovalChannel.MESSENGER);
        dialog.save();
        assertThat(dialog.savedProperty().get()).isTrue();
        model.extraWorkApproved();

        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.extraWork.approved");
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(item(proposed).approval().channel()).isEqualTo(ApprovalChannel.MESSENGER);
        assertThat(item(proposed).approval().approvedBy()).isEqualTo("Ivanova Anna Petrovna");
        assertThat(item(proposed).approval().recordedByName()).isEqualTo("Front desk");
        // The estimate's own approval stays as it was.
        assertThat(card().approval().total()).isEqualTo(new Money(50_00));
        assertThat(model.pendingProposalsProperty().get()).isZero();
        assertThat(model.mayDecide(item(proposed))).isFalse();
    }

    @Test
    void approvingExtraWorkThatIsNoLongerProposedShowsWhy() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        model.open(id);
        var dialog = approveDialog();
        dialog.prepareExtraWork(card(), item(proposed));
        workflow.move(id, proposed, WorkItemAction.CANCEL);

        dialog.channelProperty().set(ApprovalChannel.PHONE);
        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.extraWork.notProposed");
    }

    @Test
    void theFrontDeskRecordsThatTheCustomerDeclinedExtraWorkWithAnOptionalNote() {
        OrderId id = inRepair();
        WorkItemId silent = workflow.proposeExtraWork(id, 20_00);
        WorkItemId explained = workflow.proposeExtraWork(id, 30_00);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.open(id);
        assertThat(model.pendingProposalsProperty().get()).isEqualTo(2);

        var first = new DeclineExtraWorkDialogViewModel(workflow.declineExtraWork, background);
        first.prepare(id, item(silent));
        assertThat(first.itemProperty().get()).isEqualTo(item(silent));
        first.noteProperty().set("  ");
        first.save();
        assertThat(first.savedProperty().get()).isTrue();
        var second = new DeclineExtraWorkDialogViewModel(workflow.declineExtraWork, background);
        second.prepare(id, item(explained));
        second.noteProperty().set(" Will do it next season ");
        second.save();
        model.extraWorkDeclined();

        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.extraWork.declined");
        assertThat(item(silent).status()).isEqualTo(WorkItemStatus.DECLINED);
        assertThat(item(silent).history().getLast().note()).isNull();
        assertThat(item(explained).history().getLast().note()).isEqualTo("Will do it next season");
        assertThat(model.pendingProposalsProperty().get()).isZero();
    }

    @Test
    void aDeclineTheRolesDoNotAllowShowsWhy() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.open(id);
        var dialog = new DeclineExtraWorkDialogViewModel(workflow.declineExtraWork, background);
        dialog.prepare(id, item(proposed));

        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(item(proposed).status()).isEqualTo(WorkItemStatus.PROPOSED);
    }

    @Test
    void aRowShowsOneStepForwardAndKeepsTheRestInTheMenuWithCancellingLast() {
        assertThat(OrderCardViewModel.ItemControls.of(
                        List.of(WorkItemAction.START, WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL), false))
                .isEqualTo(new OrderCardViewModel.ItemControls(
                        false, WorkItemAction.START, List.of(WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL)));
        assertThat(OrderCardViewModel.ItemControls.of(
                        List.of(WorkItemAction.CANCEL, WorkItemAction.FINISH, WorkItemAction.WAIT_FOR_PARTS), false))
                .isEqualTo(new OrderCardViewModel.ItemControls(
                        false, WorkItemAction.FINISH, List.of(WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL)));
        // Parts arrived is preferred over finishing; a waiting item can do nothing else forward.
        assertThat(OrderCardViewModel.ItemControls.of(
                                List.of(WorkItemAction.FINISH, WorkItemAction.PARTS_ARRIVED), false)
                        .primary())
                .isEqualTo(WorkItemAction.PARTS_ARRIVED);
        assertThat(OrderCardViewModel.ItemControls.of(List.of(WorkItemAction.CANCEL), false))
                .isEqualTo(new OrderCardViewModel.ItemControls(false, null, List.of(WorkItemAction.CANCEL)));
        assertThat(OrderCardViewModel.ItemControls.of(List.of(), false))
                .isEqualTo(new OrderCardViewModel.ItemControls(false, null, List.of()));
        // The customer's decision takes the place in sight; withdrawing the proposal stays in the menu.
        assertThat(OrderCardViewModel.ItemControls.of(List.of(WorkItemAction.CANCEL), true))
                .isEqualTo(new OrderCardViewModel.ItemControls(true, null, List.of(WorkItemAction.CANCEL)));
    }

    @Test
    void theRowsOfTheCardSplitWhatThePersonMayDoNow() {
        OrderId id = inRepair();
        WorkItemId proposed = workflow.proposeExtraWork(id, 20_00);
        WorkItemId estimated = card(id).items().getFirst().id();
        model.open(id);

        // The owner may both record the decision and move items.
        assertThat(model.itemControls(item(proposed)))
                .isEqualTo(new OrderCardViewModel.ItemControls(true, null, List.of(WorkItemAction.CANCEL)));
        assertThat(model.itemControls(item(estimated)))
                .isEqualTo(new OrderCardViewModel.ItemControls(
                        false, WorkItemAction.START, List.of(WorkItemAction.WAIT_FOR_PARTS, WorkItemAction.CANCEL)));

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.reload();
        assertThat(model.itemControls(item(proposed)))
                .isEqualTo(new OrderCardViewModel.ItemControls(true, null, List.of()));
        assertThat(model.itemControls(item(estimated)))
                .isEqualTo(new OrderCardViewModel.ItemControls(false, null, List.of()));
    }

    private ApproveEstimateDialogViewModel approveDialog() {
        return new ApproveEstimateDialogViewModel(
                workflow.approveEstimate, workflow.approveExtraWork, workflow.openOrder, background);
    }

    /** An order whose estimate of one job the customer approved by phone: the work can start. */
    private OrderId inRepair() {
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));
        return id;
    }

    private OrderCard card(OrderId id) {
        return workflow.openOrder.handle(new OpenOrder(id));
    }

    private OrderCard.Item item(WorkItemId id) {
        return card().items().stream()
                .filter(item -> item.id().equals(id))
                .findFirst()
                .orElseThrow();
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

    /**
     * Runs like {@link DirectBackground}, except the run with the given number, which fails with an error that is not a
     * business rule after the unexpected-error dialog would show, as {@link FailingBackground} does.
     */
    private static final class BreakingBackground implements Background {

        private final int failing;
        private int runs;

        BreakingBackground(int failing) {
            this.failing = failing;
        }

        @Override
        public <T> void run(
                Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
            run(work, onDone, onRefused, () -> {});
        }

        @Override
        public <T> void run(
                Supplier<? extends T> work,
                Consumer<? super T> onDone,
                Consumer<? super DomainException> onRefused,
                Runnable onFailed) {
            if (++runs == failing) {
                onFailed.run();
            } else {
                new DirectBackground().run(work, onDone, onRefused, onFailed);
            }
        }
    }

    @Test
    void notesThatTheCustomerWasToldOnlyWhileTheVehicleWaits() {
        OrderId id = workflow.diagnosedOrder();
        model.open(id);
        assertThat(model.mayTellCustomerProperty().get()).isFalse();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        model.reload();
        assertThat(model.mayTellCustomerProperty().get()).isTrue();

        model.customerTold(ContactChannel.PHONE);

        assertThat(model.doneKeyProperty().get()).isEqualTo("orderCard.tell.done.PHONE");
        assertThat(model.cardProperty().get().told())
                .extracting(OrderCard.Told::channel, OrderCard.Told::at)
                .containsExactly(tuple(ContactChannel.PHONE, TestWorkflow.NOW));
        assertThat(model.history()).filteredOn(line -> line.told() != null).hasSize(1);

        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.reload();
        assertThat(model.mayTellCustomerProperty().get()).isFalse();
    }

    @Test
    void theReadyMessageNamesTheOrderAndWhatIsDue() {
        OrderId id = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        model.open(id);
        BoardRow order = model.cardProperty().get().order();

        var bundle = new ResourceBundleMessageSource();
        bundle.setBasename("i18n/desktop/messages");
        bundle.setDefaultEncoding("UTF-8");
        for (Locale locale : List.of(Locale.US, Locale.of("ru", "RU"))) {
            var messages = new FxMessages(bundle, locale);
            assertThat(ReadyMessage.of(order, messages))
                    .contains(order.number().toString(), MoneyFormat.format(new Money(500), locale));
            assertThat(ReadyMessage.of(order.withSubjectName("City bike"), messages))
                    .contains("City bike", order.number().toString());
        }
    }

    private OrderCardViewModel modelOn(Background on) {
        return new OrderCardViewModel(
                workflow.openOrder,
                workflow.startDiagnosis,
                workflow.recordDiagnosis,
                workflow.submitEstimate,
                workflow.closeWithoutRepair,
                workflow.declineEstimate,
                workflow.returnToDiagnosis,
                workflow.cancel,
                workflow.changeWorkItem,
                workflow.reopenWorkItem,
                workflow.recordCustomerTold,
                workflow.session,
                workflow.access,
                on,
                MESSAGES);
    }
}
