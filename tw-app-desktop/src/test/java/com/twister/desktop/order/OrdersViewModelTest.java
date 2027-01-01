package com.twister.desktop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.HeldBackground;
import com.twister.desktop.shared.OrderOpener;
import com.twister.desktop.shared.RecordingIntakeStarter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.Balance;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptedOrder;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.DueFilter;
import com.twister.workflow.order.OrdersChanged;
import com.twister.workflow.order.ShowBoard;
import com.twister.workflow.order.ShowBoardHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import javafx.collections.ListChangeListener;
import org.junit.jupiter.api.Test;

class OrdersViewModelTest {

    private static final OrdersPreset OVERDUE = OrdersPreset.of(DueFilter.OVERDUE);

    private final TestWorkflow workflow = new TestWorkflow();
    private final OrdersChangedRelay relay = new OrdersChangedRelay(Runnable::run);
    private final List<String> numbers = new ArrayList<>();
    private final OrderOpener byNumber = (number, onDone, onRefused) -> {
        numbers.add(number);
        onDone.accept(false);
    };
    private final OrdersViewModel model = model(new DirectBackground());

    @Test
    void showsActiveAndReadyOrdersAtFirst() {
        OrderId accepted = workflow.newOrder();
        OrderId ready = readyOrder();
        OrderId handedOver = readyOrder();
        workflow.handOver(handedOver);
        OrderId cancelled = workflow.newOrder();
        workflow.cancel(cancelled, "Changed their mind");

        model.shown();

        assertThat(ids()).containsExactlyInAnyOrder(accepted, ready);
        assertThat(model.totalProperty().get()).isEqualTo(2);
        assertThat(model.moreAvailable().get()).isFalse();

        model.groupProperty(StatusGroup.ACTIVE).set(false);
        model.groupProperty(StatusGroup.HANDED_OVER).set(true);
        model.groupProperty(StatusGroup.CANCELLED).set(true);

        assertThat(ids()).containsExactlyInAnyOrder(ready, handedOver, cancelled);
    }

    @Test
    void noGroupChosenShowsNothing() {
        workflow.newOrder();
        model.shown();

        for (StatusGroup group : StatusGroup.values()) {
            model.groupProperty(group).set(false);
        }

        assertThat(model.rows()).isEmpty();
        assertThat(model.totalProperty().get()).isZero();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);
    }

    @Test
    void anEmptyWorkshopOffersTheFirstOrderToWhoMayAcceptIt() {
        var intake = new RecordingIntakeStarter();
        model.setIntakeStarter(intake);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);

        model.shown();

        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(model.mayStartOrderProperty().get()).isTrue();

        model.startOrder();

        assertThat(intake.started).containsExactly("new");
    }

    @Test
    void mechanicIsNotOfferedANewOrder() {
        var intake = new RecordingIntakeStarter();
        model.setIntakeStarter(intake);
        workflow.session.switchTo(SwitchableActor.MECHANIC);

        model.shown();

        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(model.mayStartOrderProperty().get()).isFalse();

        model.startOrder();

        assertThat(intake.started).isEmpty();
    }

    @Test
    void withoutAnIntakeNobodyIsOfferedANewOrder() {
        model.shown();

        assertThat(model.mayStartOrderProperty().get()).isFalse();
    }

    @Test
    void refreshingAnEmptyBoardUpdatesTheActionForTheNextPerson() {
        var intake = new RecordingIntakeStarter();
        model.setIntakeStarter(intake);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.shown();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(model.mayStartOrderProperty().get()).isTrue();

        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.startOrder();
        assertThat(intake.started).isEmpty();
        model.refresh();

        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(model.mayStartOrderProperty().get()).isFalse();
    }

    @Test
    void noGroupChosenInAnEmptyWorkshopStillSaysThereAreNoOrders() {
        model.shown();

        for (StatusGroup group : StatusGroup.values()) {
            model.groupProperty(group).set(false);
        }

        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
    }

    @Test
    void groupsHidingEveryOrderOfferAllStatusesReadOnce() {
        OrderId cancelled = workflow.newOrder();
        workflow.cancel(cancelled, "Changed their mind");
        var background = new HeldBackground();
        var held = model(background);
        held.shown();
        background.finishAll();

        assertThat(held.rows()).isEmpty();
        assertThat(held.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);

        held.showAllStatuses();

        assertThat(background.waiting()).isEqualTo(1);
        background.finishAll();
        for (StatusGroup group : StatusGroup.values()) {
            assertThat(held.groupProperty(group).get()).as(group.name()).isTrue();
        }
        assertThat(held.rows()).extracting(BoardRow::id).containsExactly(cancelled);
        assertThat(held.emptyProperty().get()).isNull();
    }

    @Test
    void aSearchMatchingOnlyAHiddenStatusKeepsItsTextWhenAllStatusesAreShown() {
        accept("Petrov");
        OrderId cancelled = accept("Sidorov").id();
        workflow.cancel(cancelled, "Changed their mind");
        model.shown();

        model.search("Sidorov");

        assertThat(model.rows()).isEmpty();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);

        model.showAllStatuses();

        assertThat(ids()).containsExactly(cancelled);
        assertThat(model.emptyProperty().get()).isNull();
    }

    @Test
    void aSearchThatMatchesNothingChecksOtherStatusesOnlyWhenNeeded() {
        List<ShowBoard> reads = new ArrayList<>();
        var observed = model(new DirectBackground(), recording(reads));
        var petrov = accept("Petrov");
        workflow.cancel(petrov.id(), "Changed their mind");
        observed.shown();
        reads.clear();

        observed.search(" Sidorov ");

        assertThat(observed.emptyProperty().get()).isEqualTo(EmptyList.notFound("Sidorov"));
        assertThat(reads).hasSize(2);
        assertThat(reads.getLast()).isEqualTo(new ShowBoard(Set.of(), "Sidorov", 1, 0));

        reads.clear();
        observed.showAllStatuses();

        assertThat(observed.emptyProperty().get()).isEqualTo(EmptyList.notFound("Sidorov"));
        assertThat(reads).hasSize(1);
    }

    @Test
    void clearingTheSearchKeepsTheChosenGroups() {
        accept("Petrov");
        model.shown();
        model.groupProperty(StatusGroup.ACTIVE).set(false);
        model.search("Sidorov");

        model.clearSearch();

        assertThat(model.groupProperty(StatusGroup.ACTIVE).get()).isFalse();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);

        model.groupProperty(StatusGroup.ACTIVE).set(true);

        assertThat(model.rows()).hasSize(1);
        assertThat(model.emptyProperty().get()).isNull();
    }

    @Test
    void aPresetReplacesTheGroupsWithOneReadFromTheFirstPage() {
        accept("Petrov", TestWorkflow.TODAY);
        accept("Sidorov");
        workflow.clock.advance(Duration.ofDays(1));
        List<ShowBoard> reads = new ArrayList<>();
        var opened = model(new DirectBackground(), recording(reads));

        opened.show(OVERDUE);
        assertThat(reads).as("before the table is shown").isEmpty();
        opened.shown();

        assertThat(reads)
                .containsExactly(new ShowBoard(Set.of(), "", OrdersViewModel.PAGE, 0, DueFilter.OVERDUE, false));
        assertThat(opened.presetProperty().get()).isEqualTo(OVERDUE);
        assertThat(opened.rows()).extracting(BoardRow::customerSurname).containsExactly("Petrov");
        assertThat(opened.totalProperty().get()).isEqualTo(1);
        assertThat(StatusGroup.values())
                .noneMatch(group -> opened.groupProperty(group).get());
    }

    @Test
    void aPresetOnATableInUseDropsTheSearchAndReadsOnce() {
        accept("Petrov");
        List<ShowBoard> reads = new ArrayList<>();
        var used = model(new DirectBackground(), recording(reads));
        used.shown();
        used.search("Petrov");
        reads.clear();

        used.show(OrdersPreset.of(OrderStatus.ACCEPTED));

        assertThat(reads)
                .containsExactly(new ShowBoard(Set.of(OrderStatus.ACCEPTED), "", OrdersViewModel.PAGE, 0, null, false));
        // The cleared search field reports its empty text a moment later.
        used.search("");
        assertThat(reads).hasSize(1);
    }

    @Test
    void aPresetStaysForMoreRowsAndRefreshes() {
        int matching = OrdersViewModel.PAGE + 5;
        IntStream.range(0, matching).forEach(order -> accept("Petrov", TestWorkflow.TODAY));
        workflow.newOrder();
        List<ShowBoard> reads = new ArrayList<>();
        var opened = model(new DirectBackground(), recording(reads));
        opened.show(OrdersPreset.of(DueFilter.TODAY_OR_OVERDUE));
        opened.shown();

        opened.showMore();
        assertThat(opened.rows()).hasSize(matching);
        relay.on(new OrdersChanged(Set.of(OrderId.newId())));
        opened.hidden();
        opened.shown();

        assertThat(opened.rows()).hasSize(matching);
        assertThat(opened.totalProperty().get()).isEqualTo(matching);
        assertThat(reads).hasSize(4).extracting(ShowBoard::due).containsOnly(DueFilter.TODAY_OR_OVERDUE);
    }

    @Test
    void removingThePresetReturnsToTheGroupsChosenBeforeReadOnce() {
        OrderId active = workflow.newOrder();
        OrderId ready = readyOrder();
        List<ShowBoard> reads = new ArrayList<>();
        var used = model(new DirectBackground(), recording(reads));
        used.groupProperty(StatusGroup.ACTIVE).set(false);
        used.shown();
        used.show(OrdersPreset.of(OrderStatus.ACCEPTED));
        assertThat(used.rows()).extracting(BoardRow::id).containsExactly(active);
        // Another preset over the first still returns to the groups.
        used.show(OrdersPreset.of(OrderStatus.DIAGNOSIS));
        reads.clear();

        used.clearPreset();
        used.clearPreset();

        assertThat(reads).hasSize(1);
        assertThat(used.presetProperty().get()).isNull();
        assertThat(used.groupProperty(StatusGroup.ACTIVE).get()).isFalse();
        assertThat(used.groupProperty(StatusGroup.READY).get()).isTrue();
        assertThat(used.rows()).extracting(BoardRow::id).containsExactly(ready);
    }

    @Test
    void choosingAGroupDropsThePresetForThatGroupReadOnce() {
        workflow.newOrder();
        OrderId ready = readyOrder();
        List<ShowBoard> reads = new ArrayList<>();
        var opened = model(new DirectBackground(), recording(reads));
        opened.show(OrdersPreset.of(OrderStatus.ACCEPTED));
        opened.shown();
        reads.clear();

        opened.groupProperty(StatusGroup.READY).set(true);

        assertThat(reads).hasSize(1);
        assertThat(opened.presetProperty().get()).isNull();
        assertThat(opened.groupProperty(StatusGroup.ACTIVE).get()).isFalse();
        assertThat(opened.rows()).extracting(BoardRow::id).containsExactly(ready);
    }

    @Test
    void theSearchLooksWithinThePreset() {
        accept("Sidorov");
        AcceptedOrder late = accept("Sidorov", TestWorkflow.TODAY);
        accept("Petrov", TestWorkflow.TODAY);
        workflow.clock.advance(Duration.ofDays(1));
        model.show(OVERDUE);
        model.shown();

        model.search("Sidorov");
        assertThat(ids()).containsExactly(late.id());

        model.clearSearch();
        assertThat(model.rows()).hasSize(2);
        assertThat(model.presetProperty().get()).isEqualTo(OVERDUE);
    }

    @Test
    void anEmptyPresetTellsHiddenOrdersFromNoneAndUnknownNames() {
        model.show(OVERDUE);
        model.shown();
        assertThat(model.emptyProperty().get()).as("an empty workshop").isEqualTo(EmptyList.NOTHING_YET);

        OrderId order = accept("Petrov").id();
        model.refresh();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);

        model.search("Petrov");
        assertThat(model.emptyProperty().get()).as("a match the preset hides").isEqualTo(EmptyList.FILTERED_OUT);

        model.search("Sidorov");
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.notFound("Sidorov"));

        model.search("Petrov");
        model.clearPreset();
        assertThat(ids()).containsExactly(order);
        assertThat(model.emptyProperty().get()).isNull();
    }

    @Test
    void readsNothingBeforeTheTableIsShown() {
        workflow.newOrder();

        model.groupProperty(StatusGroup.CANCELLED).set(true);
        model.search("Ivanova");
        model.refresh();

        assertThat(model.rows()).isEmpty();
    }

    @Test
    void searchGoesToTheBoardAsTyped() {
        AcceptedOrder petrov = accept("Petrov");
        AcceptedOrder sidorov = accept("Sidorov");
        model.shown();

        model.search("  sidor ");
        assertThat(ids()).containsExactly(sidorov.id());

        model.search(petrov.number().toString());
        assertThat(ids()).containsExactly(petrov.id());

        // Every fixture customer has this phone.
        model.search("+375 29 123");
        assertThat(ids()).containsExactlyInAnyOrder(petrov.id(), sidorov.id());

        model.search("");
        assertThat(model.rows()).hasSize(2);
    }

    @Test
    void loadsAPageAtATimeAndKeepsWhatIsShownOnRefresh() {
        int orders = OrdersViewModel.PAGE + 5;
        IntStream.range(0, orders).forEach(order -> workflow.newOrder());
        model.shown();

        assertThat(model.rows()).hasSize(OrdersViewModel.PAGE);
        assertThat(model.totalProperty().get()).isEqualTo(orders);
        assertThat(model.moreAvailable().get()).isTrue();

        model.showMore();

        assertThat(model.rows()).hasSize(orders);
        assertThat(model.rows()).doesNotHaveDuplicates();
        assertThat(model.moreAvailable().get()).isFalse();

        model.refresh();

        assertThat(model.rows()).hasSize(orders);
    }

    @Test
    void aNewFilterStartsFromTheFirstPage() {
        IntStream.range(0, OrdersViewModel.PAGE + 5).forEach(order -> workflow.newOrder());
        model.shown();
        model.showMore();

        model.groupProperty(StatusGroup.READY).set(false);

        assertThat(model.rows()).hasSize(OrdersViewModel.PAGE);
    }

    @Test
    void showMoreDoesNotAppendWhileAFilterChangeIsPending() {
        IntStream.range(0, OrdersViewModel.PAGE + 5).forEach(order -> workflow.newOrder());
        var matching = accept("Sidorov");
        var background = new HeldBackground();
        var held = model(background);
        held.shown();
        background.finishNext();
        var firstPage = List.copyOf(held.rows());

        held.search(matching.number().toString());
        held.showMore();

        assertThat(background.waiting()).isEqualTo(1);
        assertThat(held.rows()).containsExactlyElementsOf(firstPage);
        background.finishNext();
        assertThat(held.rows()).extracting(BoardRow::id).containsExactly(matching.id());
    }

    @Test
    void followsOrderChangesOnlyWhileShown() {
        model.shown();
        OrderId first = workflow.newOrder();

        relay.on(new OrdersChanged(Set.of(first)));

        assertThat(ids()).containsExactly(first);

        model.hidden();
        OrderId second = workflow.newOrder();
        relay.on(new OrdersChanged(Set.of(second)));

        assertThat(ids()).containsExactly(first);

        model.shown();

        assertThat(ids()).containsExactlyInAnyOrder(first, second);
    }

    @Test
    void changesDuringALoadAreReadOnceItIsDone() {
        var background = new HeldBackground();
        var held = model(background);
        held.shown();
        assertThat(background.waiting()).isEqualTo(1);

        held.refresh();
        held.refresh();
        assertThat(background.waiting()).isEqualTo(1);

        OrderId accepted = workflow.newOrder();
        background.finishNext();
        assertThat(background.waiting()).isEqualTo(1);

        background.finishNext();
        assertThat(background.waiting()).isZero();
        assertThat(held.rows()).extracting(BoardRow::id).containsExactly(accepted);
    }

    @Test
    void anUnexpectedReadFailureRunsTheQueuedRefreshOnceAndAllowsAnotherRefresh() {
        var board =
                new ShowBoardHandler(
                        workflow.queries, workflow.subjects, workflow.session, workflow.access, workflow.clock) {
                    private int failuresLeft = 2;

                    @Override
                    public Board handle(ShowBoard command) {
                        if (failuresLeft > 0) {
                            failuresLeft--;
                            throw new IllegalStateException("Read failed");
                        }
                        return super.handle(command);
                    }
                };
        var background = new HeldBackground();
        var held = model(background, board);
        OrderId order = workflow.newOrder();
        held.shown();
        held.refresh();
        held.refresh();

        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        assertThat(background.waiting()).isEqualTo(1);
        assertThatThrownBy(background::finishNext).isInstanceOf(IllegalStateException.class);
        assertThat(background.waiting()).isZero();

        held.refresh();

        assertThat(background.waiting()).isEqualTo(1);
        background.finishNext();
        assertThat(held.rows()).extracting(BoardRow::id).containsExactly(order);
    }

    @Test
    void anAnswerToAnOlderFilterIsDropped() {
        var background = new HeldBackground();
        var held = model(background);
        accept("Petrov");
        AcceptedOrder sidorov = accept("Sidorov");
        held.shown();

        held.search("Sidorov");
        background.finishLast();
        background.finishNext();

        assertThat(held.rows()).extracting(BoardRow::id).containsExactly(sidorov.id());
    }

    @Test
    void frontDeskCancelsAnActiveOrderWithAReason() {
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        OrderId order = workflow.newOrder();
        model.shown();
        BoardRow row = model.rows().getFirst();

        assertThat(model.mayCancel()).isTrue();
        assertThat(model.canCancel(row)).isTrue();

        model.cancel(row, "Changed their mind");

        assertThat(model.doneKeyProperty().get()).isEqualTo("orders.cancelled");
        assertThat(workflow.stored(order).status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(model.rows()).isEmpty();
    }

    @Test
    void aReasonIsRequired() {
        OrderId order = workflow.newOrder();
        model.shown();

        model.cancel(model.rows().getFirst(), " ");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.cancel.reason");
        assertThat(workflow.stored(order).status()).isEqualTo(OrderStatus.ACCEPTED);
    }

    @Test
    void mechanicMayNotCancel() {
        OrderId order = workflow.newOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.shown();
        BoardRow row = model.rows().getFirst();

        assertThat(model.mayCancel()).isFalse();
        assertThat(model.canCancel(row)).isFalse();

        model.cancel(row, "Changed their mind");

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(workflow.stored(order).status()).isEqualTo(OrderStatus.ACCEPTED);
    }

    @Test
    void staleCancellationRefreshesTheBoardAndShowsTheMessage() {
        OrderId id = workflow.newOrder();
        model.shown();
        BoardRow shown = model.rows().getFirst();
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        assertThat(shown.version()).isLessThan(workflow.stored(id).version());

        model.cancel(shown, "Changed their mind");

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(model.rows().getFirst().status()).isEqualTo(OrderStatus.DIAGNOSIS);
    }

    @Test
    void aReadyOrderCannotBeCancelled() {
        readyOrder();
        model.shown();

        assertThat(model.canCancel(model.rows().getFirst())).isFalse();
        assertThat(model.canCancel(null)).isFalse();
    }

    @Test
    void overdueOrdersComeFirstAndAreMarked() {
        OrderId later = workflow.newOrder();
        workflow.changeDueDate.handle(new ChangeDueDate(later, TestWorkflow.DUE, TestWorkflow.DUE.plusDays(10)));
        OrderId late = workflow.newOrder();
        workflow.clock.advance(Duration.ofDays(5));

        model.shown();

        assertThat(model.rows())
                .extracting(BoardRow::id, BoardRow::overdue)
                .containsExactly(tuple(late, true), tuple(later, false));
    }

    @Test
    void rowsCountTheExtraWorkAwaitingTheCustomer() {
        OrderId quiet = workflow.newOrder();
        OrderId waiting = workflow.diagnosedOrder();
        workflow.addItem(waiting, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(waiting));
        workflow.approveEstimate.handle(
                new ApproveEstimate(waiting, workflow.stored(waiting).version(), ApprovalChannel.PHONE, "Ivanova"));
        workflow.proposeExtraWork(waiting, 20_00);
        workflow.proposeExtraWork(waiting, 30_00);

        model.shown();

        assertThat(model.rows())
                .extracting(BoardRow::id, BoardRow::pendingProposals)
                .containsExactlyInAnyOrder(tuple(quiet, 0), tuple(waiting, 2));
    }

    @Test
    void opensTheOrderThroughTheScreensOpener() {
        List<OrderId> opened = new ArrayList<>();
        OrderId order = workflow.newOrder();
        model.setOpener(opened::add);

        model.openOrder(order);
        model.openOrder(null);

        assertThat(opened).containsExactly(order);
    }

    @Test
    void theDebtFilterShowsHandedOverOrdersStillOwedFor() {
        OrderId inDebt = handedOverWithAFee();
        OrderId paid = handedOverWithAFee();
        workflow.pay(paid, 500);
        OrdersViewModel model = model(new DirectBackground());
        model.shown();

        // The heading over the amounts changes together with the rows, never above the old ones.
        List<Boolean> dueWithRows = new ArrayList<>();
        model.rows().addListener((ListChangeListener<BoardRow>)
                change -> dueWithRows.add(model.amountsDueProperty().get()));
        assertThat(model.amountsDueProperty().get()).isFalse();

        model.show(OrdersPreset.OWED);

        assertThat(model.rows()).extracting(BoardRow::id).containsExactly(inDebt);
        assertThat(dueWithRows).isNotEmpty().containsOnly(true);

        workflow.pay(inDebt, 500);
        model.refresh();

        assertThat(model.rows()).isEmpty();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.FILTERED_OUT);
    }

    private OrderId handedOverWithAFee() {
        OrderId id = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        workflow.handOver(id);
        return id;
    }

    @Test
    void namesTheCustomerSurnameFirstWithoutMissingParts() {
        BoardRow row = new BoardRow(
                OrderId.newId(),
                new OrderNumber(2026, 1),
                OrderStatus.ACCEPTED,
                CustomerId.newId(),
                "Petrova",
                "Anna",
                null,
                null,
                null,
                null,
                "Noise",
                new Money(0),
                true,
                new Balance(Money.ZERO, Money.ZERO),
                TestWorkflow.NOW,
                TestWorkflow.DUE,
                false,
                0,
                null,
                null,
                1);

        assertThat(OrdersViewModel.customerName(row)).isEqualTo("Petrova Anna");
    }

    private OrdersViewModel model(Background background) {
        return model(background, workflow.showBoard);
    }

    private OrdersViewModel model(Background background, ShowBoardHandler board) {
        return new OrdersViewModel(
                board, workflow.cancel, byNumber, relay, workflow.access, workflow.session, background);
    }

    private List<OrderId> ids() {
        return model.rows().stream().map(BoardRow::id).toList();
    }

    private ShowBoardHandler recording(List<ShowBoard> reads) {
        return new ShowBoardHandler(
                workflow.queries, workflow.subjects, workflow.session, workflow.access, workflow.clock) {
            @Override
            public Board handle(ShowBoard command) {
                reads.add(command);
                return super.handle(command);
            }
        };
    }

    private AcceptedOrder accept(String surname) {
        return accept(surname, TestWorkflow.DUE);
    }

    private AcceptedOrder accept(String surname, LocalDate due) {
        return workflow.accept.handle(new AcceptOrder(
                workflow.customers.register(surname), workflow.subjects.register(), "Noise", IntakeNotes.NONE, due));
    }

    private OrderId readyOrder() {
        OrderId order = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(order));
        return order;
    }

    @Test
    void enterSearchesAndLooksForTheOrderWithThisNumberInAnyStatus() {
        workflow.newOrder();
        model.shown();

        model.submit(" 1999-0001 ");

        assertThat(numbers).containsExactly("1999-0001");
        assertThat(model.rows()).isEmpty();
    }

    @Test
    void workNobodyPricedYetIsNotFree() {
        OrderId id = workflow.newOrder();
        model.shown();
        assertThat(model.rows()).extracting(BoardRow::id).containsExactly(id);

        assertThat(OrdersViewModel.awaitsEstimate(model.rows().getFirst())).isTrue();

        // Work for nothing is an estimate.
        OrderId free = workflow.diagnosedOrder();
        workflow.addItem(free, 0);
        model.shown();
        assertThat(model.rows())
                .filteredOn(row -> row.id().equals(free))
                .singleElement()
                .matches(row -> !OrdersViewModel.awaitsEstimate(row));
    }
}
