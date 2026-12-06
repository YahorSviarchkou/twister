package com.twister.desktop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.desktop.shared.RecordingIntakeStarter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptedOrder;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.OrdersChanged;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class OrdersViewModelTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private final OrdersChangedRelay relay = new OrdersChangedRelay(Runnable::run);
    private final OrdersViewModel model = model(new DirectBackground());

    @Test
    void showsActiveAndReadyOrdersAtFirst() {
        OrderId accepted = workflow.newOrder();
        OrderId ready = readyOrder();
        OrderId handedOver = readyOrder();
        workflow.handOver.handle(new HandOverOrder(handedOver));
        OrderId cancelled = workflow.newOrder();
        workflow.cancel.handle(new CancelOrder(cancelled, "Changed their mind"));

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
    void ownerAndFrontDeskStartANewOrder() {
        var intake = new RecordingIntakeStarter();

        for (var actor : List.of(SwitchableActor.OWNER, SwitchableActor.FRONT_DESK)) {
            workflow.session.switchTo(actor);
            var table = model(new DirectBackground());
            table.setIntakeStarter(intake);
            table.shown();

            assertThat(table.mayStartOrderProperty().get())
                    .as(actor.displayName())
                    .isTrue();
            table.startOrder();
        }

        assertThat(intake.started).containsExactly("new", "new");
    }

    @Test
    void mechanicStartsNoOrder() {
        var intake = new RecordingIntakeStarter();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.setIntakeStarter(intake);
        model.shown();

        model.startOrder();

        assertThat(model.mayStartOrderProperty().get()).isFalse();
        assertThat(intake.started).isEmpty();
    }

    @Test
    void noNewOrderWithoutAnIntake() {
        model.shown();

        model.startOrder();

        assertThat(model.mayStartOrderProperty().get()).isFalse();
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
    void aReadyOrderCannotBeCancelled() {
        readyOrder();
        model.shown();

        assertThat(model.canCancel(model.rows().getFirst())).isFalse();
        assertThat(model.canCancel(null)).isFalse();
    }

    @Test
    void overdueOrdersComeFirstAndAreMarked() {
        OrderId later = workflow.newOrder();
        workflow.changeDueDate.handle(new ChangeDueDate(later, TestWorkflow.DUE.plusDays(10)));
        OrderId late = workflow.newOrder();
        workflow.clock.advance(Duration.ofDays(5));

        model.shown();

        assertThat(model.rows())
                .extracting(BoardRow::id, BoardRow::overdue)
                .containsExactly(tuple(late, true), tuple(later, false));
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
                TestWorkflow.NOW,
                TestWorkflow.DUE,
                false);

        assertThat(OrdersViewModel.customerName(row)).isEqualTo("Petrova Anna");
    }

    private OrdersViewModel model(Background background) {
        return new OrdersViewModel(
                workflow.showBoard, workflow.cancel, relay, workflow.access, workflow.session, background);
    }

    private List<OrderId> ids() {
        return model.rows().stream().map(BoardRow::id).toList();
    }

    private AcceptedOrder accept(String surname) {
        return workflow.accept.handle(new AcceptOrder(
                workflow.customers.register(surname), workflow.subjects.register(), "Noise", TestWorkflow.DUE));
    }

    private OrderId readyOrder() {
        OrderId order = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(order));
        return order;
    }
}
