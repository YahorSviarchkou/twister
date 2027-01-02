package com.twister.workflow.order;

import static com.twister.workflow.order.support.TestWorkflow.DUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderAction;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The board and the order card read through the real use cases: subjects named, late orders first, actions offered. */
class OrderBoardScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void boardNamesTheSubjectsAndPutsLateOrdersFirst() {
        OrderId later = intake("Ivanova", "Blue Cube", DUE.plusDays(3));
        OrderId soon = intake("Orlova", "Red Kugoo", DUE);

        Board onTime = workflow.showBoard.handle(new ShowBoard(Set.of(), null, 10, 0));
        workflow.clock.advance(Duration.ofDays(5));
        Board afterDue = workflow.showBoard.handle(new ShowBoard(Set.of(), "", 10, 0));

        assertThat(onTime.rows()).extracting(BoardRow::id).containsExactly(soon, later);
        assertThat(onTime.rows()).extracting(BoardRow::overdue).containsExactly(false, false);
        assertThat(onTime.rows())
                .extracting(BoardRow::subjectName, BoardRow::customerSurname)
                .containsExactly(tuple("Red Kugoo", "Orlova"), tuple("Blue Cube", "Ivanova"));
        assertThat(afterDue.rows()).extracting(BoardRow::overdue).containsExactly(true, false);
        assertThat(afterDue.total()).isEqualTo(2);
    }

    @Test
    void textIsReadAsAnOrderNumberAPhoneOrAName() {
        OrderId first = intake("Ivanova", "Blue Cube", DUE);
        OrderId second = intake("Orlova", "Red Kugoo", DUE);
        workflow.startDiagnosis.handle(new StartDiagnosis(second));

        assertThat(search("2026-0002")).containsExactly(second);
        assertThat(search("2025-0002")).isEmpty();
        // Every fake customer has the phone +375291234567.
        assertThat(search("+375 29 123")).containsExactly(first, second);
        assertThat(search("0002")).containsExactly(second);
        assertThat(search("orlova anna")).containsExactly(second);
        assertThat(search(" - ")).isEmpty();
        assertThat(workflow.showBoard
                        .handle(new ShowBoard(Set.of(OrderStatus.ACCEPTED), "Anna", 10, 0))
                        .rows())
                .extracting(BoardRow::id)
                .containsExactly(first);
    }

    @Test
    void dueFilterNarrowsTheBoardAlongWithTheSearchText() {
        OrderId late = intake("Ivanova", "Blue Cube", DUE);
        intake("Orlova", "Red Kugoo", DUE);
        intake("Ivanova", "Green Trek", DUE.plusDays(1));
        workflow.clock.advance(Duration.ofDays(5));

        Board board = workflow.showBoard.handle(new ShowBoard(Set.of(), "Ivanova", 10, 0, DueFilter.OVERDUE, false));

        assertThat(board.rows()).extracting(BoardRow::id).containsExactly(late);
        assertThat(board.total()).isOne();
    }

    @Test
    void cardOffersWhatTheOrderAndEachItemAllowNow() {
        OrderId id = intake("Ivanova", "Blue Cube", DUE);
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 0, "Worn chain", new Money(500)));
        WorkItemId chain = workflow.addItem(id, 2_000);

        OrderCard card = workflow.openOrder.handle(new OpenOrder(id));

        assertThat(card.order().subjectName()).isEqualTo("Blue Cube");
        assertThat(card.order().status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(card.actions())
                .containsExactlyInAnyOrder(OrderAction.SUBMIT_ESTIMATE, OrderAction.CANCEL)
                .isEqualTo(workflow.stored(id).availableActions());
        // During diagnosis an item can only be dropped from the estimate.
        assertThat(card.items()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(chain);
            assertThat(item.actions()).containsExactly(WorkItemAction.CANCEL);
        });
        assertThat(card.diagnosis().byName()).isEqualTo("Owner");
        assertThat(card.history()).extracting(StatusEntry::byName).containsOnly("Owner");
    }

    @Test
    void unknownOrderIsNotFound() {
        OrderId unknown = OrderId.newId();

        assertThatThrownBy(() -> workflow.openOrder.handle(new OpenOrder(unknown)))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.notFound"));
    }

    @Test
    void readingNeedsTheViewPermission() {
        OrderId id = workflow.newOrder();
        var nobody = new ShowBoardHandler(
                workflow.queries, workflow.subjects, workflow.session, (actor, permission) -> false, workflow.clock);
        var nobodyOpens = new OpenOrderHandler(
                workflow.queries,
                workflow.orders,
                workflow.subjects,
                workflow.session,
                (actor, permission) -> false,
                workflow.clock);

        assertThatThrownBy(() -> nobody.handle(new ShowBoard(Set.of(), null, 10, 0)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> nobodyOpens.handle(new OpenOrder(id))).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void pageSizeMustBePositiveAndOffsetNotNegative() {
        assertThatThrownBy(() -> workflow.showBoard.handle(new ShowBoard(Set.of(), null, 0, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> workflow.showBoard.handle(new ShowBoard(Set.of(), null, 10, -1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(workflow.showBoard.handle(new ShowBoard(null, null, 10, 0)).rows())
                .isEmpty();
    }

    private OrderId intake(String surname, String vehicle, LocalDate dueDate) {
        CustomerId customer = workflow.customers.register(surname);
        SubjectId subject = workflow.subjects.register(vehicle);
        return workflow.accept
                .handle(new AcceptOrder(customer, subject, "Makes a noise", IntakeNotes.NONE, dueDate))
                .id();
    }

    private List<OrderId> search(String text) {
        return workflow.showBoard.handle(new ShowBoard(Set.of(), text, 10, 0)).rows().stream()
                .map(BoardRow::id)
                .toList();
    }

    @Test
    void theWholeNumberFindsTheOrderInAnyStatus() {
        OrderId id = workflow.newOrder();
        String number = workflow.stored(id).number().toString();
        workflow.newOrder();

        assertThat(workflow.find.handle(new FindOrder(" " + number + "\n"))).contains(id);
        workflow.cancel(id, "Changed mind");
        assertThat(workflow.find.handle(new FindOrder(number))).contains(id);

        String sequence = number.substring(number.indexOf('-') + 1);
        for (String other : List.of(sequence, "1999-" + sequence, "Petrova", "", "-")) {
            assertThat(workflow.find.handle(new FindOrder(other))).as(other).isEmpty();
        }
        assertThat(workflow.find.handle(new FindOrder(null))).isEmpty();
        var nobody =
                new FindOrderHandler(workflow.queries, workflow.session, (actor, permission) -> false, workflow.clock);
        assertThatThrownBy(() -> nobody.handle(new FindOrder(number))).isInstanceOf(AccessDeniedException.class);
    }

    // The card works the conditions out by itself, so it is held against what the order says.
    @Test
    void theCardNamesWhatKeepsTheEstimateBackAsTheOrderDoes() {
        OrderId id = workflow.newOrder();
        assertThat(card(id).missingForEstimate()).isEmpty();

        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        assertRefusedAsNamed(id, "order.diagnosis.missing", "order.estimate.empty");

        workflow.addItem(id, 0);
        assertRefusedAsNamed(id, "order.diagnosis.missing");

        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 0, "Worn chain", Money.ZERO));
        assertThat(card(id).missingForEstimate()).isEmpty();
        assertThat(card(id).actions()).contains(OrderAction.SUBMIT_ESTIMATE);

        OrderId diagnosed = workflow.diagnosedOrder();
        assertRefusedAsNamed(diagnosed, "order.estimate.empty");

        workflow.submitEstimate.handle(new SubmitEstimate(id));
        assertThat(card(id).missingForEstimate()).isEmpty();
    }

    private void assertRefusedAsNamed(OrderId id, String... keys) {
        assertThat(card(id).missingForEstimate()).containsExactly(keys);
        assertThat(card(id).actions()).doesNotContain(OrderAction.SUBMIT_ESTIMATE);
        assertThatThrownBy(() -> workflow.submitEstimate.handle(new SubmitEstimate(id)))
                .hasFieldOrPropertyWithValue("messageKey", keys[0]);
    }

    private OrderCard card(OrderId id) {
        return workflow.openOrder.handle(new OpenOrder(id));
    }
}
