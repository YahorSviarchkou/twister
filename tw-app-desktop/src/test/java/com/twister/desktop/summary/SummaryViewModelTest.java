package com.twister.desktop.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemAction;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.OrdersChanged;
import com.twister.workflow.order.ShowSummary;
import com.twister.workflow.order.ShowSummaryHandler;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.Summary;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SummaryViewModelTest {

    private static final LocalDate TODAY = TestWorkflow.TODAY;
    private static final Duration ONE_DAY = Duration.ofDays(1);

    private final TestWorkflow workflow = new TestWorkflow();
    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final OrdersChangedRelay relay = new OrdersChangedRelay(Runnable::run);
    private final HeldBackground background = new HeldBackground();
    private final SummaryViewModel model = model(background, handler(workflow.access));

    @BeforeEach
    void someoneIsSignedIn() {
        session.signIn(SwitchableActor.FRONT_DESK);
    }

    @Test
    void showsTheCountsAndTheOrdersToLookAfter() {
        OrderId late = accept(TODAY);
        OrderId dueNow = accept(TODAY.plusDays(1));
        OrderId parts = orderWaitingForParts();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(workflow.diagnosedOrder()));
        workflow.clock.advance(ONE_DAY);

        model.shown();
        background.finishAll();

        Summary summary = model.summaryProperty().get();
        assertThat(summary.counts().overdue()).isEqualTo(1);
        assertThat(summary.counts().dueToday()).isEqualTo(1);
        assertThat(summary.counts().byStatus())
                .containsEntry(OrderStatus.ACCEPTED, 2)
                .containsEntry(OrderStatus.WAITING_FOR_PARTS, 1)
                .containsEntry(OrderStatus.READY, 1);
        assertThat(summary.due()).extracting(BoardRow::id).containsExactly(late, dueNow);
        assertThat(summary.waiting()).extracting(BoardRow::id).containsExactly(parts);
        assertThat(model.moreDue()).isFalse();
        assertThat(model.moreWaiting()).isFalse();
    }

    @Test
    void theListsAreShortAndTellWhenThereAreMore() {
        // Overdue and due today count together.
        accept(TODAY);
        IntStream.range(1, SummaryViewModel.ROWS).forEach(order -> accept(TODAY.plusDays(1)));
        IntStream.range(0, SummaryViewModel.ROWS).forEach(order -> orderWaitingForParts());
        workflow.clock.advance(ONE_DAY);
        model.shown();
        background.finishAll();

        assertThat(model.summaryProperty().get().due()).hasSize(SummaryViewModel.ROWS);
        assertThat(model.moreDue()).isFalse();
        assertThat(model.summaryProperty().get().waiting()).hasSize(SummaryViewModel.ROWS);
        assertThat(model.moreWaiting()).isFalse();

        accept(TODAY.plusDays(1));
        orderWaitingForParts();
        changed();
        background.finishAll();

        assertThat(model.summaryProperty().get().due()).hasSize(SummaryViewModel.ROWS);
        assertThat(model.moreDue()).isTrue();
        assertThat(model.summaryProperty().get().waiting()).hasSize(SummaryViewModel.ROWS);
        assertThat(model.moreWaiting()).isTrue();
    }

    @Test
    void nothingIsKnownBeforeTheFirstAnswer() {
        model.shown();

        assertThat(model.summaryProperty().get()).isNull();
        assertThat(model.moreDue()).isFalse();
        assertThat(model.moreWaiting()).isFalse();
    }

    @Test
    void whoMayNotViewOrdersSeesTheRefusalOnly() {
        var refused = model(new DirectBackground(), handler((actor, permission) -> false));

        refused.shown();

        assertThat(refused.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(refused.summaryProperty().get()).isNull();
    }

    @Test
    void followsOrderChangesOnlyWhileShown() {
        model.shown();
        background.finishAll();

        workflow.newOrder();
        changed();
        background.finishAll();
        assertThat(accepted()).isEqualTo(1);

        model.hidden();
        workflow.newOrder();
        changed();
        assertThat(background.waiting()).isZero();
        assertThat(accepted()).isEqualTo(1);

        model.shown();
        background.finishAll();
        assertThat(accepted()).isEqualTo(2);
    }

    @Test
    void theLastNumbersStayWhileTheNextAreRead() {
        workflow.newOrder();
        model.shown();
        background.finishAll();

        workflow.newOrder();
        changed();

        assertThat(background.waiting()).isEqualTo(1);
        assertThat(accepted()).isEqualTo(1);
    }

    @Test
    void changesDuringAReadAreReadOnceItIsDone() {
        model.shown();
        changed();
        changed();
        assertThat(background.waiting()).isEqualTo(1);

        workflow.newOrder();
        background.finishNext();
        assertThat(background.waiting()).isEqualTo(1);
        background.finishNext();

        assertThat(background.waiting()).isZero();
        assertThat(accepted()).isEqualTo(1);
    }

    @Test
    void anAnswerFromBeforeTheScreenWasLeftIsDropped() {
        model.shown();
        model.hidden();
        model.shown();
        workflow.newOrder();
        background.finishLast();
        assertThat(accepted()).isEqualTo(1);

        workflow.newOrder();
        background.finishNext();

        assertThat(accepted()).isEqualTo(1);
    }

    @Test
    void anAnswerAfterTheSignOutIsDroppedAndTheNextSignInReadsAnew() {
        model.shown();
        session.lock();
        background.finishAll();
        assertThat(model.summaryProperty().get()).isNull();
        assertThat(model.errorKeyProperty().get()).isNull();

        changed();
        assertThat(background.waiting()).as("reads while locked").isZero();

        session.signIn(SwitchableActor.FRONT_DESK);
        assertThat(background.waiting()).isEqualTo(1);
        background.finishAll();
        assertThat(model.summaryProperty().get()).isNotNull();
    }

    @Test
    void anAnswerForThePreviousPersonIsDropped() {
        model.shown();
        session.signIn(SwitchableActor.MECHANIC);
        assertThat(background.waiting()).isEqualTo(2);

        background.finishNext();
        assertThat(model.summaryProperty().get()).isNull();

        background.finishNext();
        assertThat(model.summaryProperty().get()).isNotNull();
    }

    @Test
    void loadedBehindTheSignInScreenItReadsOnceSomeoneSignsIn() {
        session.lock();

        model.shown();
        assertThat(background.waiting()).isZero();

        session.signIn(SwitchableActor.MECHANIC);
        assertThat(background.waiting()).isEqualTo(1);
    }

    @Test
    void anotherSignInDoesNotConcernAScreenThatWasLeft() {
        model.shown();
        background.finishAll();
        model.hidden();

        session.signIn(SwitchableActor.MECHANIC);

        assertThat(background.waiting()).isZero();
    }

    @Test
    void aFailedReadKeepsTheNumbersAndDoesNotBlockTheNext() {
        var failing = new FailingOnce();
        var shown = model(background, failing);
        workflow.newOrder();
        shown.shown();
        background.finishAll();

        failing.fail = true;
        changed();
        changed();
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        assertThat(shown.summaryProperty().get().counts().byStatus()).containsEntry(OrderStatus.ACCEPTED, 1);
        assertThat(background.waiting()).as("the refresh asked for meanwhile").isEqualTo(1);

        workflow.newOrder();
        background.finishNext();
        assertThat(shown.summaryProperty().get().counts().byStatus()).containsEntry(OrderStatus.ACCEPTED, 2);
        changed();
        assertThat(background.waiting()).isEqualTo(1);
    }

    @Test
    void aNewDayIsReadAgainWhileShown() {
        accept(TODAY.plusDays(1));
        model.shown();
        background.finishAll();

        model.checkDay();
        assertThat(background.waiting()).as("the same day").isZero();

        workflow.clock.advance(ONE_DAY);
        model.checkDay();
        model.checkDay();
        assertThat(background.waiting()).isEqualTo(1);
        background.finishAll();
        assertThat(model.summaryProperty().get().today()).isEqualTo(TODAY.plusDays(1));
        assertThat(model.summaryProperty().get().counts().dueToday()).isEqualTo(1);

        model.hidden();
        workflow.clock.advance(ONE_DAY);
        model.checkDay();
        assertThat(background.waiting()).as("not on the screen").isZero();
    }

    @Test
    void aNewDayThatCannotBeReadIsTriedOnceAndNotWhileLocked() {
        var failing = new FailingOnce();
        var shown = model(background, failing);
        shown.shown();
        background.finishAll();
        workflow.clock.advance(ONE_DAY);

        session.lock();
        shown.checkDay();
        assertThat(background.waiting()).as("locked").isZero();

        failing.fail = true;
        session.signIn(SwitchableActor.FRONT_DESK);
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        shown.checkDay();
        assertThat(background.waiting()).as("the day the sign-in tried").isZero();

        workflow.clock.advance(ONE_DAY);
        failing.fail = true;
        shown.checkDay();
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        shown.checkDay();
        assertThat(background.waiting()).as("the same new day").isZero();

        workflow.clock.advance(ONE_DAY);
        shown.checkDay();
        assertThat(background.waiting()).as("the day after").isEqualTo(1);
    }

    @Test
    void aNewDayIsReadEvenIfTheFirstReadFailed() {
        var failing = new FailingOnce();
        var shown = model(background, failing);
        failing.fail = true;
        shown.shown();
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        shown.checkDay();
        assertThat(background.waiting()).as("the same day").isZero();

        workflow.clock.advance(ONE_DAY);
        failing.fail = true;
        shown.checkDay();
        assertThat(background.waiting()).isEqualTo(1);
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);

        shown.checkDay();
        assertThat(background.waiting()).as("the new day again").isZero();
    }

    private SummaryViewModel model(Background background, ShowSummaryHandler handler) {
        return new SummaryViewModel(handler, relay, session, workflow.clock, background);
    }

    // As the person at the PC, while the orders are prepared by the owner of the test workflow.
    private ShowSummaryHandler handler(AccessPolicy access) {
        return new ShowSummaryHandler(workflow.queries, workflow.subjects, session, access, workflow.clock);
    }

    private void changed() {
        relay.on(new OrdersChanged(Set.of(OrderId.newId())));
    }

    private int accepted() {
        return model.summaryProperty().get().counts().byStatus().get(OrderStatus.ACCEPTED);
    }

    private OrderId accept(LocalDate due) {
        return workflow.accept
                .handle(new AcceptOrder(
                        workflow.customers.register("Ivanova"),
                        workflow.subjects.register(),
                        "Noise",
                        IntakeNotes.NONE,
                        due))
                .id();
    }

    private OrderId orderWaitingForParts() {
        OrderId id = workflow.diagnosedOrder();
        var item = workflow.addItem(id, 10_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);
        return id;
    }

    /** Fails the next read when told to, with an error that is not a business rule. */
    private final class FailingOnce extends ShowSummaryHandler {

        private boolean fail;

        private FailingOnce() {
            super(workflow.queries, workflow.subjects, session, workflow.access, workflow.clock);
        }

        @Override
        public Summary handle(ShowSummary command) {
            if (fail) {
                fail = false;
                throw new IllegalStateException("Read failed");
            }
            return super.handle(command);
        }
    }
}
