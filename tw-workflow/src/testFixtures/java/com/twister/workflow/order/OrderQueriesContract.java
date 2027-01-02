package com.twister.workflow.order;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ApprovalPolicy;
import com.twister.domain.order.Balance;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.Payment;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The {@link OrderQueries} contract. Every implementation extends this class, so the in-memory fake and the storage
 * adapter read orders the same way, and the adapter's queries agree with the rules of the aggregate the fake applies.
 */
public abstract class OrderQueriesContract {

    protected static final UserId MECHANIC = new UserId(UUID.fromString("7a2b3c4d-0000-4000-8000-000000000001"));
    protected static final UserId FRONT_DESK = new UserId(UUID.fromString("7a2b3c4d-0000-4000-8000-000000000002"));
    protected static final long BRAKES = 7;
    protected static final long CHAIN = 8;
    protected static final long PADS = 42;

    private static final Customer ANNA = new Customer(
            new CustomerId(UUID.fromString("7a2b3c4d-0000-4000-8000-000000000003")),
            "Petrova",
            "Anna",
            "Sergeevna",
            "+375334445566",
            null);
    private static final Customer MARIA = new Customer(
            new CustomerId(UUID.fromString("7a2b3c4d-0000-4000-8000-000000000004")),
            "Orlova",
            "Maria",
            null,
            "+375447778899",
            null);
    private static final Instant MONDAY = Instant.parse("2026-11-30T09:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    /** Starts every test on an empty store; called before the contract stores what it needs. */
    protected abstract void start();

    protected abstract OrderRepository orders();

    protected abstract OrderQueries queries();

    protected abstract void storeUser(UserId id, String displayName);

    protected abstract void storeCustomer(Customer customer);

    /** Adds the service, or renames it if it is stored. */
    protected abstract void storeServiceType(long id, String name);

    /** Adds the spare, or renames it if it is stored. */
    protected abstract void storeSpare(long id, String name);

    @BeforeEach
    void storeWhatOrdersPointTo() {
        start();
        storeUser(MECHANIC, "Oleg");
        storeUser(FRONT_DESK, "Irina");
        storeCustomer(ANNA);
        storeCustomer(MARIA);
        storeServiceType(BRAKES, "Brake service");
        storeServiceType(CHAIN, "Chain replacement");
        storeSpare(PADS, "Brake pads");
    }

    @Test
    void boardRowShowsTheOrderAtAGlance() {
        SubjectId bike = new SubjectId(UUID.randomUUID());
        RepairOrder order = accepted(ANNA, bike, MONDAY, LocalDate.of(2026, 12, 12));
        estimated(order);

        Board board = queries().board(BoardFilter.all(TODAY, 10));

        assertThat(board.total()).isOne();
        assertThat(board.rows())
                .containsExactly(new BoardRow(
                        order.id(),
                        new OrderNumber(2026, 1),
                        OrderStatus.APPROVAL,
                        ANNA.id(),
                        "Petrova",
                        "Anna",
                        "Sergeevna",
                        "+375334445566",
                        bike,
                        null,
                        "Squeaky brakes",
                        // Brakes 3000 + 2 x 1250 for pads, chain 2000; the cancelled wash does not count.
                        new Money(7_500),
                        true,
                        // The work and the diagnosis fee of 1500.
                        new Balance(new Money(9_000), Money.ZERO),
                        MONDAY,
                        LocalDate.of(2026, 12, 12),
                        false,
                        0,
                        null,
                        null,
                        // Saved twice: once accepted, once estimated.
                        2));
    }

    @Test
    void workForNothingIsToldFromNoWork() {
        RepairOrder order = accepted(ANNA, MONDAY, TODAY);
        assertThat(onlyRow().hasWork()).isFalse();

        order = orders().get(order.id());
        order.startDiagnosis(MECHANIC, MONDAY);
        order.addWorkItem(BRAKES, Money.ZERO, List.of(), MECHANIC, MONDAY);
        orders().save(order);
        assertThat(onlyRow().hasWork()).isTrue();
        assertThat(onlyRow().estimateTotal()).isEqualTo(Money.ZERO);

        order = orders().get(order.id());
        WorkItem free = order.items().getFirst();
        order.changeWorkItem(free.id(), free.status(), WorkItemAction.CANCEL, order.version(), MECHANIC, MONDAY);
        orders().save(order);
        assertThat(onlyRow().hasWork()).isFalse();
    }

    private BoardRow onlyRow() {
        return queries().board(BoardFilter.all(TODAY, 10)).rows().getFirst();
    }

    @Test
    void boardAndCardCarryTheStoredVersion() {
        RepairOrder accepted = accepted(ANNA, MONDAY, TODAY);
        estimated(accepted);
        RepairOrder order = orders().get(accepted.id());
        order.approveEstimate(
                order.version(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, MONDAY.plusSeconds(600));
        orders().save(order);
        long stored = orders().get(order.id()).version();

        assertThat(stored).isEqualTo(order.version() + 1);
        assertThat(queries().board(BoardFilter.all(TODAY, 10)).rows())
                .singleElement()
                .extracting(BoardRow::version)
                .isEqualTo(stored);
        assertThat(queries().details(order.id(), TODAY).orElseThrow().order().version())
                .isEqualTo(stored);
    }

    @Test
    void boardRowCountsTheExtraWorkAwaitingTheCustomer() {
        RepairOrder accepted = accepted(ANNA, MONDAY, TODAY);
        estimated(accepted);
        RepairOrder order = orders().get(accepted.id());
        order.approveEstimate(
                order.version(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, MONDAY.plusSeconds(600));
        order.proposeExtraWork(
                BRAKES, new Money(300), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, MONDAY.plusSeconds(660));
        WorkItem approvedLater = order.proposeExtraWork(
                CHAIN, new Money(400), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, MONDAY.plusSeconds(660));
        orders().save(order);
        RepairOrder decided = orders().get(order.id());
        decided.approveExtraWork(
                approvedLater.id(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, MONDAY.plusSeconds(720));
        orders().save(decided);

        assertThat(queries().board(BoardFilter.all(TODAY, 10)).rows())
                .extracting(BoardRow::pendingProposals)
                .containsExactly(1);
        assertThat(queries().details(order.id(), TODAY).orElseThrow().order().pendingProposals())
                .isOne();
    }

    @Test
    void statusesNarrowTheBoardAndNoneShowAll() {
        accepted(ANNA, MONDAY, TODAY);
        RepairOrder inDiagnosis = accepted(MARIA, MONDAY, TODAY);
        inDiagnosis.startDiagnosis(MECHANIC, MONDAY.plusSeconds(60));
        orders().save(inDiagnosis);
        RepairOrder cancelled = accepted(ANNA, MONDAY, TODAY);
        cancelled.cancel(cancelled.version(), "Changed their mind", FRONT_DESK, MONDAY.plusSeconds(60));
        orders().save(cancelled);

        Board open = queries().board(filter(Set.of(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS), null, null, null));
        Board all = queries().board(BoardFilter.all(TODAY, 10));

        assertThat(open.rows())
                .extracting(BoardRow::status)
                .containsExactly(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS);
        assertThat(open.total()).isEqualTo(2);
        assertThat(all.total()).isEqualTo(3);
        assertThat(queries()
                        .details(cancelled.id(), TODAY)
                        .orElseThrow()
                        .history()
                        .getLast()
                        .note())
                .isEqualTo("Changed their mind");
    }

    @Test
    void textFindsOrdersByNumberNameOrPhone() {
        accepted(ANNA, MONDAY, TODAY);
        accepted(MARIA, MONDAY, TODAY);
        accepted(ANNA, MONDAY, TODAY);

        assertThat(sequences(numberFilter(2026, 2))).containsExactly(2);
        assertThat(sequences(numberFilter(2027, 2))).isEmpty();
        assertThat(sequences(numberFilter(null, 3))).containsExactly(3);
        assertThat(sequences(filter(Set.of(), "petrova", null, null))).containsExactly(1, 3);
        assertThat(sequences(filter(Set.of(), "anna PETROVA", null, null))).containsExactly(1, 3);
        assertThat(sequences(filter(Set.of(), "Orlova Anna", null, null))).isEmpty();
        assertThat(sequences(filter(Set.of(), null, null, "44777"))).containsExactly(2);
        // Plain digits are a number or a phone fragment: sequence 1, or Maria's phone with a 1 in it.
        assertThat(sequences(filter(Set.of(), null, 1, "1"))).containsExactly(1);
        assertThat(sequences(filter(Set.of(), null, 9, "9"))).containsExactly(2);
        // Statuses and text both apply.
        assertThat(sequences(filter(Set.of(OrderStatus.DIAGNOSIS), "petrova", null, null)))
                .isEmpty();
    }

    @Test
    void cyrillicNamesAreFoundInAnyCaseWithYoAsYe() {
        for (Customer customer : List.of(
                new Customer(CustomerId.newId(), "Петрова", "Анна", "Сергеевна", null, null),
                new Customer(CustomerId.newId(), "Королёв", "Пётр", null, null, null),
                new Customer(CustomerId.newId(), "Королев_а", "Олег", null, null, null))) {
            storeCustomer(customer);
            accepted(customer, MONDAY, TODAY);
        }

        // The fake and the SQLite adapter fold search text the same way.
        assertThat(sequences(filter(Set.of(), "петрова", null, null))).containsExactly(1);
        assertThat(sequences(filter(Set.of(), "ПЕТРОВА анна", null, null))).containsExactly(1);
        assertThat(sequences(filter(Set.of(), "СЕРГЕЕВНА", null, null))).containsExactly(1);
        assertThat(sequences(filter(Set.of(), "королев", null, null))).containsExactly(2, 3);
        assertThat(sequences(filter(Set.of(), "КОРОЛЁВ петр", null, null))).containsExactly(2);
        assertThat(sequences(filter(Set.of(), "в_а", null, null))).containsExactly(3);
        assertThat(sequences(filter(Set.of(), "%", null, null))).isEmpty();
    }

    @Test
    void customerOrSubjectNarrowsTheBoardToTheirOrders() {
        SubjectId bike = new SubjectId(UUID.randomUUID());
        SubjectId scooter = new SubjectId(UUID.randomUUID());
        accepted(ANNA, bike, MONDAY, TODAY);
        accepted(MARIA, scooter, MONDAY, TODAY);
        RepairOrder cancelled = accepted(ANNA, scooter, MONDAY, TODAY);
        cancelled.cancel(cancelled.version(), "Changed their mind", FRONT_DESK, MONDAY.plusSeconds(60));
        orders().save(cancelled);

        assertThat(sequences(BoardFilter.ofCustomer(ANNA.id(), TODAY))).containsExactly(1, 3);
        assertThat(sequences(BoardFilter.ofSubject(scooter, TODAY))).containsExactly(2, 3);
        assertThat(sequences(new BoardFilter(Set.of(), null, null, null, null, TODAY, 10, 0, ANNA.id(), scooter)))
                .containsExactly(3);
        assertThat(sequences(BoardFilter.ofSubject(new SubjectId(UUID.randomUUID()), TODAY)))
                .isEmpty();
    }

    @Test
    void overdueOrdersComeFirstThenByDueDateAndNumber() {
        RepairOrder lateLonger = accepted(ANNA, MONDAY, LocalDate.of(2026, 12, 5));
        RepairOrder readyAfterDue = readyOrder(LocalDate.of(2026, 12, 3));
        RepairOrder dueLatest = accepted(MARIA, MONDAY, LocalDate.of(2026, 12, 12));
        RepairOrder dueSoon = accepted(MARIA, MONDAY, LocalDate.of(2026, 12, 11));
        RepairOrder dueSoonToo = accepted(ANNA, MONDAY, LocalDate.of(2026, 12, 11));
        RepairOrder late = accepted(MARIA, MONDAY, LocalDate.of(2026, 12, 8));
        RepairOrder dueToday = accepted(ANNA, MONDAY, TODAY);

        Board board = queries().board(BoardFilter.all(TODAY, 10));

        assertThat(board.rows())
                .extracting(BoardRow::id)
                .containsExactly(
                        lateLonger.id(),
                        late.id(),
                        readyAfterDue.id(),
                        dueToday.id(),
                        dueSoon.id(),
                        dueSoonToo.id(),
                        dueLatest.id());
        assertThat(board.rows())
                .extracting(BoardRow::overdue)
                .containsExactly(true, true, false, false, false, false, false);
    }

    @Test
    void emptyStoreHasZeroCountsInStatusOrder() {
        OrderCounts counts = queries().counts(TODAY);

        assertThat(counts.byStatus())
                .containsExactly(
                        entry(OrderStatus.ACCEPTED, 0),
                        entry(OrderStatus.DIAGNOSIS, 0),
                        entry(OrderStatus.APPROVAL, 0),
                        entry(OrderStatus.IN_PROGRESS, 0),
                        entry(OrderStatus.WAITING_FOR_PARTS, 0),
                        entry(OrderStatus.READY, 0));
        assertThat(counts.overdue()).isZero();
        assertThat(counts.dueToday()).isZero();
        assertThatThrownBy(() -> counts.byStatus().put(OrderStatus.ACCEPTED, 1))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void countsMatchBoardTotalsAndExcludeFinishedWorkFromDueCounts() {
        LocalDate yesterday = TODAY.minusDays(1);
        LocalDate tomorrow = TODAY.plusDays(1);
        accepted(ANNA, MONDAY, yesterday);
        accepted(ANNA, MONDAY, TODAY);
        accepted(ANNA, MONDAY, tomorrow);
        inDiagnosis(yesterday);
        estimated(accepted(MARIA, MONDAY, tomorrow));
        for (LocalDate dueDate : List.of(yesterday, TODAY)) {
            readyOrder(dueDate);
            RepairOrder handedOver = readyOrder(dueDate);
            handedOver.handOver(handedOver.version(), null, null, FRONT_DESK, MONDAY.plusSeconds(180));
            orders().save(handedOver);
            RepairOrder cancelled = accepted(ANNA, MONDAY, dueDate);
            cancelled.cancel(cancelled.version(), "Changed their mind", FRONT_DESK, MONDAY.plusSeconds(60));
            orders().save(cancelled);
        }

        OrderCounts counts = queries().counts(TODAY);

        assertThat(counts.byStatus())
                .containsExactly(
                        entry(OrderStatus.ACCEPTED, 3),
                        entry(OrderStatus.DIAGNOSIS, 1),
                        entry(OrderStatus.APPROVAL, 1),
                        entry(OrderStatus.IN_PROGRESS, 0),
                        entry(OrderStatus.WAITING_FOR_PARTS, 0),
                        entry(OrderStatus.READY, 2));
        assertThat(counts.overdue()).isEqualTo(2);
        assertThat(counts.dueToday()).isOne();
        counts.byStatus()
                .forEach((status, count) -> assertThat(queries()
                                .board(dueFilter(Set.of(status), null, 1, 0))
                                .total())
                        .as("board total for %s", status)
                        .isEqualTo(count));
        assertThat(queries().board(dueFilter(Set.of(), DueFilter.OVERDUE, 1, 0)).total())
                .isEqualTo(counts.overdue());
        assertThat(queries().board(dueFilter(Set.of(), DueFilter.TODAY, 1, 0)).total())
                .isEqualTo(counts.dueToday());
        assertThat(queries()
                        .board(dueFilter(Set.of(), DueFilter.TODAY_OR_OVERDUE, 1, 0))
                        .total())
                .isEqualTo(counts.overdue() + counts.dueToday());
    }

    @ParameterizedTest
    @EnumSource(DueFilter.class)
    void dueFilterCombinesWithStatusAndPaging(DueFilter due) {
        LocalDate yesterday = TODAY.minusDays(1);
        OrderId todayFirst = accepted(ANNA, MONDAY, TODAY).id();
        OrderId todaySecond = accepted(MARIA, MONDAY, TODAY).id();
        OrderId overdueFirst = accepted(MARIA, MONDAY, yesterday).id();
        OrderId overdueSecond = accepted(ANNA, MONDAY, yesterday).id();
        OrderId overdueInDiagnosis = inDiagnosis(yesterday);
        OrderId todayInDiagnosis = inDiagnosis(TODAY);
        accepted(ANNA, MONDAY, TODAY.plusDays(1));

        Board all = queries().board(dueFilter(Set.of(), due, 10, 0));
        Board page = queries().board(dueFilter(Set.of(OrderStatus.ACCEPTED), due, 1, 1));

        List<OrderId> expected = switch (due) {
            case OVERDUE -> List.of(overdueFirst, overdueSecond, overdueInDiagnosis);
            case TODAY -> List.of(todayFirst, todaySecond, todayInDiagnosis);
            case TODAY_OR_OVERDUE ->
                List.of(overdueFirst, overdueSecond, overdueInDiagnosis, todayFirst, todaySecond, todayInDiagnosis);
        };
        assertThat(all.rows()).extracting(BoardRow::id).containsExactlyElementsOf(expected);
        assertThat(all.total()).isEqualTo(expected.size());
        assertThat(page.rows())
                .extracting(BoardRow::id)
                .containsExactly(due == DueFilter.TODAY ? todaySecond : overdueSecond);
        assertThat(page.total()).isEqualTo(due == DueFilter.TODAY_OR_OVERDUE ? 4 : 2);
    }

    @Test
    void limitAndOffsetPageThroughTheBoard() {
        for (int day = 11; day <= 15; day++) {
            accepted(ANNA, MONDAY, LocalDate.of(2026, 12, day));
        }

        Board second = queries().board(new BoardFilter(Set.of(), null, null, null, null, TODAY, 2, 2));
        Board beyond = queries().board(new BoardFilter(Set.of(), null, null, null, null, TODAY, 2, 6));

        assertThat(second.rows()).extracting(row -> row.number().sequence()).containsExactly(3, 4);
        assertThat(second.total()).isEqualTo(5);
        assertThat(beyond.rows()).isEmpty();
        assertThat(beyond.total()).isEqualTo(5);
    }

    @Test
    void cardShowsItemsPartsHistoriesAndNames() {
        SubjectId bike = new SubjectId(UUID.randomUUID());
        RepairOrder order = accepted(ANNA, bike, MONDAY, LocalDate.of(2026, 12, 12));
        List<WorkItem> items = estimated(order);
        RepairOrder loaded = orders().get(order.id());
        loaded.approveEstimate(
                loaded.version(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, MONDAY.plusSeconds(600));
        loaded.changeWorkItem(
                items.getFirst().id(),
                WorkItemStatus.CREATED,
                WorkItemAction.START,
                loaded.version(),
                MECHANIC,
                MONDAY.plusSeconds(660));
        orders().save(loaded);

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();
        assertThat(card.intake()).isEqualTo(new IntakeNotes("Scratched frame", "Charger"));

        assertThat(card.order().id()).isEqualTo(order.id());
        assertThat(card.order().status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(card.order().estimateTotal()).isEqualTo(new Money(7_500));
        assertThat(card.order().subjectId()).isEqualTo(bike);
        assertThat(card.order().subjectName()).isNull();
        assertThat(card.diagnosis())
                .isEqualTo(new OrderCard.Diagnosis(
                        "Worn brake pads, loose chain", new Money(1_500), MECHANIC, "Oleg", MONDAY.plusSeconds(90)));
        assertThat(card.approval())
                .isEqualTo(new OrderCard.EstimateApproval(
                        ApprovalChannel.PHONE,
                        "Anna Petrova",
                        new Money(7_500),
                        FRONT_DESK,
                        "Irina",
                        MONDAY.plusSeconds(600)));
        assertThat(card.items())
                .extracting(OrderCard.Item::serviceTypeName, OrderCard.Item::status, OrderCard.Item::total)
                .containsExactly(
                        tuple("Brake service", WorkItemStatus.IN_PROGRESS, new Money(5_500)),
                        tuple("Chain replacement", WorkItemStatus.CREATED, new Money(2_000)),
                        tuple("Brake service", WorkItemStatus.CANCELLED, new Money(500)));
        OrderCard.Item brakes = card.items().getFirst();
        assertThat(brakes.id()).isEqualTo(items.getFirst().id());
        assertThat(brakes.serviceTypeId()).isEqualTo(BRAKES);
        assertThat(brakes.labour()).isEqualTo(new Money(3_000));
        assertThat(brakes.parts())
                .containsExactly(new OrderCard.Part(PADS, "Brake pads", 2, new Money(1_250), new Money(2_500)));
        assertThat(brakes.history())
                .containsExactly(
                        new StatusEntry<>(
                                null, WorkItemStatus.CREATED, MECHANIC, "Oleg", MONDAY.plusSeconds(120), null),
                        new StatusEntry<>(
                                WorkItemStatus.CREATED,
                                WorkItemStatus.IN_PROGRESS,
                                MECHANIC,
                                "Oleg",
                                MONDAY.plusSeconds(660),
                                null));
        assertThat(card.history())
                .containsExactly(
                        new StatusEntry<>(null, OrderStatus.ACCEPTED, FRONT_DESK, "Irina", MONDAY, null),
                        new StatusEntry<>(
                                OrderStatus.ACCEPTED,
                                OrderStatus.DIAGNOSIS,
                                MECHANIC,
                                "Oleg",
                                MONDAY.plusSeconds(60),
                                null),
                        new StatusEntry<>(
                                OrderStatus.DIAGNOSIS,
                                OrderStatus.APPROVAL,
                                MECHANIC,
                                "Oleg",
                                MONDAY.plusSeconds(300),
                                null),
                        new StatusEntry<>(
                                OrderStatus.APPROVAL,
                                OrderStatus.IN_PROGRESS,
                                FRONT_DESK,
                                "Irina",
                                MONDAY.plusSeconds(600),
                                null));
        assertThat(card.actions()).isEmpty();
        assertThat(card.items()).allSatisfy(item -> assertThat(item.actions()).isEmpty());
    }

    @Test
    void cardShowsAllExtraWorkAndOnlyApprovedExtrasRaiseTheTotal() {
        RepairOrder accepted = accepted(ANNA, MONDAY, TODAY);
        estimated(accepted);
        RepairOrder order = orders().get(accepted.id());
        Instant estimateApprovedAt = MONDAY.plusSeconds(600);
        Instant proposedAt = MONDAY.plusSeconds(660);
        Instant decidedAt = MONDAY.plusSeconds(720);
        order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, estimateApprovedAt);
        WorkItem pending = order.proposeExtraWork(
                BRAKES, new Money(300), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, proposedAt);
        WorkItem declined = order.proposeExtraWork(
                BRAKES, new Money(400), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, proposedAt);
        WorkItem approved = order.proposeExtraWork(
                BRAKES,
                new Money(500),
                List.of(new PartLine(PADS, 1, new Money(1_250))),
                ApprovalPolicy.ALWAYS_ASK,
                MECHANIC,
                proposedAt);
        order.declineExtraWork(declined.id(), "Keep the existing part", FRONT_DESK, decidedAt);
        order.approveExtraWork(approved.id(), ApprovalChannel.MESSENGER, "Anna Petrova", FRONT_DESK, decidedAt);
        orders().save(order);

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();

        assertThat(card.order().estimateTotal()).isEqualTo(new Money(9_250));
        assertThat(queries().board(BoardFilter.all(TODAY, 10)).rows())
                .extracting(BoardRow::estimateTotal)
                .containsExactly(new Money(9_250));
        assertThat(card.approval())
                .isEqualTo(new OrderCard.EstimateApproval(
                        ApprovalChannel.PHONE,
                        "Anna Petrova",
                        new Money(7_500),
                        FRONT_DESK,
                        "Irina",
                        estimateApprovedAt));
        assertThat(card.items().subList(3, card.items().size()))
                .extracting(OrderCard.Item::id, OrderCard.Item::status, OrderCard.Item::total, OrderCard.Item::approval)
                .containsExactly(
                        tuple(pending.id(), WorkItemStatus.PROPOSED, new Money(300), null),
                        tuple(declined.id(), WorkItemStatus.DECLINED, new Money(400), null),
                        tuple(
                                approved.id(),
                                WorkItemStatus.CREATED,
                                new Money(1_750),
                                new OrderCard.EstimateApproval(
                                        ApprovalChannel.MESSENGER,
                                        "Anna Petrova",
                                        new Money(1_750),
                                        FRONT_DESK,
                                        "Irina",
                                        decidedAt)));
    }

    @Test
    void cardShowsDueDateMovesOldestFirstWithStaffNames() {
        LocalDate original = TODAY.plusDays(2);
        LocalDate first = original.plusDays(3);
        LocalDate second = first.minusDays(1);
        Instant firstAt = MONDAY.plusSeconds(60).plusNanos(123_456_789);
        Instant secondAt = firstAt.plusSeconds(60);
        RepairOrder order = accepted(ANNA, MONDAY, original);
        order.changeDueDate(order.dueDate(), first, TODAY, FRONT_DESK, firstAt);
        order.changeDueDate(order.dueDate(), second, TODAY, MECHANIC, secondAt);
        orders().save(order);

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();

        assertThat(card.order().dueDate()).isEqualTo(second);
        assertThat(card.dueDateMoves())
                .containsExactly(
                        new OrderCard.DueDateMove(original, first, FRONT_DESK, "Irina", firstAt),
                        new OrderCard.DueDateMove(first, second, MECHANIC, "Oleg", secondAt));
    }

    @Test
    void cardShowsEarlierDiagnosesWithStaffNames() {
        RepairOrder order = accepted(ANNA, MONDAY, TODAY);
        order.startDiagnosis(MECHANIC, MONDAY);
        order.recordDiagnosis(0, "Worn pads", new Money(500), MECHANIC, MONDAY.plusSeconds(60));
        order.recordDiagnosis(1, "Worn pads, bent rotor", new Money(700), FRONT_DESK, MONDAY.plusSeconds(120));
        orders().save(order);

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();

        assertThat(card.diagnosis().findings()).isEqualTo("Worn pads, bent rotor");
        assertThat(card.diagnosisVersion()).isEqualTo(2).isEqualTo(order.diagnosisVersion());
        assertThat(card.earlierDiagnoses())
                .containsExactly(new OrderCard.EarlierDiagnosis(
                        new OrderCard.Diagnosis("Worn pads", new Money(500), MECHANIC, "Oleg", MONDAY.plusSeconds(60)),
                        FRONT_DESK,
                        "Irina",
                        MONDAY.plusSeconds(120)));
    }

    @Test
    void aReadyOrderTellsHowLongItWaitsAndWhenTheCustomerWasTold() {
        RepairOrder order = ready(accepted(ANNA, MONDAY, TODAY), MONDAY.plusSeconds(60));
        orders().save(order);
        assertThat(onlyRow(order).readySince()).isEqualTo(MONDAY.plusSeconds(60));
        assertThat(onlyRow(order).toldAt()).isNull();

        RepairOrder stored = orders().get(order.id());
        stored.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, MONDAY.plusSeconds(120));
        stored.recordCustomerTold(ContactChannel.MESSENGER, MECHANIC, MONDAY.plusSeconds(180));
        orders().save(stored);

        assertThat(onlyRow(order).toldAt()).isEqualTo(MONDAY.plusSeconds(180));
        assertThat(queries().details(order.id(), TODAY).orElseThrow().told())
                .containsExactly(
                        new OrderCard.Told(ContactChannel.PHONE, FRONT_DESK, "Irina", MONDAY.plusSeconds(120)),
                        new OrderCard.Told(ContactChannel.MESSENGER, MECHANIC, "Oleg", MONDAY.plusSeconds(180)));

        RepairOrder leaving = orders().get(order.id());
        leaving.handOver(leaving.version(), null, null, FRONT_DESK, MONDAY.plusSeconds(240));
        orders().save(leaving);
        assertThat(onlyRow(order).readySince()).isNull();
        assertThat(onlyRow(order).toldAt()).isNull();
    }

    @Test
    void whatTheCustomerWasToldBeforeTheOrderWentBackNoLongerCounts() {
        RepairOrder order = ready(accepted(ANNA, MONDAY, TODAY), MONDAY.plusSeconds(60));
        order.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, MONDAY.plusSeconds(120));
        order.returnToDiagnosis(order.version(), "Agreed after all", FRONT_DESK, MONDAY.plusSeconds(180));
        order.closeWithoutRepair(MECHANIC, MONDAY.plusSeconds(240));
        orders().save(order);

        assertThat(onlyRow(order).readySince()).isEqualTo(MONDAY.plusSeconds(240));
        assertThat(onlyRow(order).toldAt()).isNull();
        assertThat(queries().details(order.id(), TODAY).orElseThrow().told()).hasSize(1);

        RepairOrder stored = orders().get(order.id());
        stored.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, MONDAY.plusSeconds(300));
        orders().save(stored);
        assertThat(onlyRow(order).toldAt()).isEqualTo(MONDAY.plusSeconds(300));
    }

    @Test
    void amongReadyOrdersTheOneThatHasWaitedLongestComesFirst() {
        RepairOrder dueFirst = ready(accepted(ANNA, MONDAY, TODAY), MONDAY.plusSeconds(200));
        RepairOrder waitsLonger = ready(accepted(MARIA, MONDAY, TODAY.plusDays(5)), MONDAY.plusSeconds(100));
        orders().save(dueFirst);
        orders().save(waitsLonger);

        assertThat(queries()
                        .board(new BoardFilter(Set.of(OrderStatus.READY), null, null, null, null, TODAY, 10, 0))
                        .rows())
                .extracting(BoardRow::id)
                .containsExactly(waitsLonger.id(), dueFirst.id());
        assertThat(queries().board(BoardFilter.all(TODAY, 10)).rows())
                .extracting(BoardRow::id)
                .containsExactly(dueFirst.id(), waitsLonger.id());
    }

    private BoardRow onlyRow(RepairOrder order) {
        BoardRow row = queries().board(BoardFilter.all(TODAY, 10)).rows().getFirst();
        assertThat(row.id()).isEqualTo(order.id());
        return row;
    }

    @Test
    void whatAPersonDidIsListedAcrossOrdersNewestFirst() {
        RepairOrder first = accepted(ANNA, MONDAY, TODAY);
        first.startDiagnosis(MECHANIC, MONDAY.plusSeconds(10));
        first.recordDiagnosis(0, "Worn pads", Money.ZERO, MECHANIC, MONDAY.plusSeconds(20));
        first.recordDiagnosis(1, "Worn pads, bent rotor", new Money(700), FRONT_DESK, MONDAY.plusSeconds(30));
        first.addWorkItem(BRAKES, new Money(3_000), List.of(), MECHANIC, MONDAY.plusSeconds(40));
        first.submitEstimate(ApprovalPolicy.ALWAYS_ASK, MECHANIC, MONDAY.plusSeconds(50));
        first.approveEstimate(first.version(), ApprovalChannel.PHONE, "Anna", FRONT_DESK, MONDAY.plusSeconds(60));
        WorkItem extra = first.proposeExtraWork(
                CHAIN, new Money(2_000), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, MONDAY.plusSeconds(70));
        first.approveExtraWork(extra.id(), ApprovalChannel.MESSENGER, "Anna", FRONT_DESK, MONDAY.plusSeconds(80));
        orders().save(first);
        RepairOrder second = ready(accepted(MARIA, MONDAY.plusSeconds(1), TODAY), MONDAY.plusSeconds(90));
        second.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, MONDAY.plusSeconds(100));
        second.changeDueDate(TODAY, TODAY.plusDays(1), TODAY, FRONT_DESK, MONDAY.plusSeconds(110));
        second.recordPayment(
                second.version(),
                new Payment(
                        PaymentKind.PAYMENT,
                        new Money(50),
                        PaymentMethod.CASH,
                        null,
                        "Tip",
                        FRONT_DESK,
                        MONDAY.plusSeconds(120)));
        orders().save(second);

        assertThat(queries().recentBy(FRONT_DESK, 50))
                .extracting(PersonAction::number, PersonAction::at, PersonAction::what)
                .containsExactly(
                        did(second, 120, new PersonAction.PaymentRecorded(PaymentKind.PAYMENT, new Money(50), "Tip")),
                        did(second, 110, new PersonAction.DueDateMoved(TODAY, TODAY.plusDays(1))),
                        did(second, 100, new PersonAction.CustomerTold(ContactChannel.PHONE)),
                        did(
                                first,
                                80,
                                new PersonAction.ItemMoved(
                                        "Chain replacement", WorkItemStatus.PROPOSED, WorkItemStatus.CREATED, null)),
                        did(
                                first,
                                80,
                                new PersonAction.ExtraWorkApproved("Chain replacement", ApprovalChannel.MESSENGER)),
                        did(
                                first,
                                60,
                                new PersonAction.OrderMoved(OrderStatus.APPROVAL, OrderStatus.IN_PROGRESS, null)),
                        did(first, 60, new PersonAction.EstimateApproved(ApprovalChannel.PHONE)),
                        did(first, 30, new PersonAction.Diagnosed("Worn pads, bent rotor")),
                        did(second, 1, new PersonAction.OrderMoved(null, OrderStatus.ACCEPTED, null)),
                        did(first, 0, new PersonAction.OrderMoved(null, OrderStatus.ACCEPTED, null)));
        assertThat(queries().recentBy(MECHANIC, 50))
                .extracting(PersonAction::what)
                .contains(
                        new PersonAction.Diagnosed("Worn pads"),
                        new PersonAction.ItemMoved("Brake service", null, WorkItemStatus.CREATED, null))
                .doesNotContain(new PersonAction.Diagnosed("Worn pads, bent rotor"));
        assertThat(queries().recentBy(FRONT_DESK, 2))
                .extracting(PersonAction::orderId)
                .containsOnly(second.id());
        assertThat(queries().recentBy(UserId.newId(), 50)).isEmpty();
    }

    private static Tuple did(RepairOrder order, long seconds, PersonAction.What what) {
        return tuple(order.number(), MONDAY.plusSeconds(seconds), what);
    }

    // Issue 225: an order at the limit, paid in full and with as much cancelled work again, is still read.
    @Test
    void anOrderAtTheLimitOfAmountsIsRead() {
        RepairOrder order = accepted(ANNA, MONDAY, TODAY);
        order.startDiagnosis(MECHANIC, MONDAY);
        order.recordDiagnosis(0, "Worn pads", Money.ZERO, MECHANIC, MONDAY);
        WorkItem dropped = order.addWorkItem(BRAKES, Money.LIMIT, List.of(), MECHANIC, MONDAY);
        order.changeWorkItem(dropped.id(), dropped.status(), WorkItemAction.CANCEL, order.version(), MECHANIC, MONDAY);
        order.addWorkItem(BRAKES, Money.LIMIT, List.of(), MECHANIC, MONDAY);
        order.recordPayment(
                order.version(),
                new Payment(PaymentKind.PAYMENT, Money.LIMIT, PaymentMethod.CARD, null, null, FRONT_DESK, MONDAY));
        orders().save(order);

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();

        assertThat(card.order().estimateTotal()).isEqualTo(Money.LIMIT);
        assertThat(card.order().balance().paid()).isEqualTo(Money.LIMIT);
    }

    @Test
    void cardOfAnOverdueOrderSaysSo() {
        RepairOrder order = accepted(MARIA, MONDAY, LocalDate.of(2026, 12, 1));

        OrderCard card = queries().details(order.id(), TODAY).orElseThrow();

        assertThat(card.order().overdue()).isTrue();
        assertThat(card.diagnosis()).isNull();
        assertThat(card.approval()).isNull();
        assertThat(card.items()).isEmpty();
        assertThat(card.dueDateMoves()).isEmpty();
        assertThat(card.order().estimateTotal()).isEqualTo(Money.ZERO);
        assertThat(card.order().customerPatronymic()).isNull();
    }

    @Test
    void aRenameLeavesEarlierOrdersAsTheyWere() {
        RepairOrder earlier = accepted(ANNA, MONDAY, TODAY);
        estimated(earlier);

        storeServiceType(BRAKES, "Brake overhaul");
        storeSpare(PADS, "Ceramic pads");
        // A later change of the earlier order does not take the new names over.
        RepairOrder changed = orders().get(earlier.id());
        changed.approveEstimate(
                changed.version(), ApprovalChannel.PHONE, "Anna Petrova", FRONT_DESK, MONDAY.plusSeconds(600));
        orders().save(changed);
        RepairOrder later = accepted(MARIA, MONDAY, TODAY);
        estimated(later);

        assertThat(firstItem(earlier).serviceTypeName()).isEqualTo("Brake service");
        assertThat(firstItem(earlier).parts().getFirst().spareName()).isEqualTo("Brake pads");
        assertThat(firstItem(later).serviceTypeName()).isEqualTo("Brake overhaul");
        assertThat(firstItem(later).parts().getFirst().spareName()).isEqualTo("Ceramic pads");
    }

    private OrderCard.Item firstItem(RepairOrder order) {
        return queries().details(order.id(), TODAY).orElseThrow().items().getFirst();
    }

    @Test
    void cardListsThePaymentsAndTheBalance() {
        RepairOrder accepted = accepted(ANNA, MONDAY, TODAY);
        estimated(accepted);
        pay(accepted.id(), payment(PaymentKind.PAYMENT, 4_000, PaymentMethod.CARD, "0042", null, 600));
        pay(accepted.id(), payment(PaymentKind.CORRECTION, 1_000, PaymentMethod.CASH, null, "Typed wrong", 660));

        OrderCard card = queries().details(accepted.id(), TODAY).orElseThrow();

        assertThat(card.order().balance()).isEqualTo(new Balance(new Money(9_000), new Money(3_000)));
        assertThat(card.payments())
                .containsExactly(
                        new OrderCard.PaymentLine(
                                PaymentKind.PAYMENT,
                                new Money(4_000),
                                PaymentMethod.CARD,
                                "0042",
                                null,
                                FRONT_DESK,
                                "Irina",
                                MONDAY.plusSeconds(600)),
                        new OrderCard.PaymentLine(
                                PaymentKind.CORRECTION,
                                new Money(1_000),
                                PaymentMethod.CASH,
                                null,
                                "Typed wrong",
                                FRONT_DESK,
                                "Irina",
                                MONDAY.plusSeconds(660)));
        assertThat(queries().board(BoardFilter.all(TODAY, 10)).rows())
                .singleElement()
                .extracting(BoardRow::balance)
                .isEqualTo(card.order().balance());
    }

    @Test
    void owedFilterFindsHandedOverOrdersWithADebt() {
        RepairOrder inDebt = charged(TODAY);
        handOver(inDebt, payment(PaymentKind.PAYMENT, 499, PaymentMethod.CASH, null, null, 180));
        RepairOrder paid = charged(TODAY);
        handOver(paid, payment(PaymentKind.PAYMENT, 500, PaymentMethod.CASH, null, null, 180));
        RepairOrder takenBack = charged(TODAY);
        handOver(takenBack, payment(PaymentKind.PAYMENT, 500, PaymentMethod.CASH, null, null, 180));
        pay(takenBack.id(), payment(PaymentKind.CORRECTION, 500, PaymentMethod.CASH, null, "Wrong order", 240));
        handOver(readyOrder(TODAY), null);
        // Still in the workshop: the payment comes at the handover.
        charged(TODAY);

        var owed = new BoardFilter(Set.of(), null, null, null, null, TODAY, 10, 0, null, true);

        assertThat(sequences(owed))
                .containsExactly(inDebt.number().sequence(), takenBack.number().sequence());
        assertThat(queries().board(owed).total()).isEqualTo(2);
    }

    @Test
    void unknownOrderHasNoCard() {
        assertThat(queries().details(OrderId.newId(), TODAY)).isEmpty();
    }

    /**
     * Takes the order through the diagnosis to the estimate: brakes with two pads, a chain, and a wash cancelled on
     * the customer's wish. Returns the items in the order they were added.
     */
    private List<WorkItem> estimated(RepairOrder accepted) {
        RepairOrder order = orders().get(accepted.id());
        order.startDiagnosis(MECHANIC, MONDAY.plusSeconds(60));
        order.recordDiagnosis(0, "Worn brake pads, loose chain", new Money(1_500), MECHANIC, MONDAY.plusSeconds(90));
        WorkItem brakes = order.addWorkItem(
                BRAKES,
                new Money(3_000),
                List.of(new PartLine(PADS, 2, new Money(1_250))),
                MECHANIC,
                MONDAY.plusSeconds(120));
        WorkItem chain = order.addWorkItem(CHAIN, new Money(2_000), List.of(), MECHANIC, MONDAY.plusSeconds(180));
        WorkItem wash = order.addWorkItem(BRAKES, new Money(500), List.of(), MECHANIC, MONDAY.plusSeconds(240));
        order.submitEstimate(ApprovalPolicy.ALWAYS_ASK, MECHANIC, MONDAY.plusSeconds(300));
        order.changeWorkItem(
                wash.id(),
                WorkItemStatus.CREATED,
                WorkItemAction.CANCEL,
                order.version(),
                FRONT_DESK,
                MONDAY.plusSeconds(360));
        orders().save(order);
        return List.of(brakes, chain, wash);
    }

    private RepairOrder accepted(Customer customer, Instant at, LocalDate dueDate) {
        return accepted(customer, new SubjectId(UUID.randomUUID()), at, dueDate);
    }

    /** Diagnosed and closed without repair at {@code at}; not stored. */
    private static RepairOrder ready(RepairOrder order, Instant at) {
        order.startDiagnosis(MECHANIC, MONDAY);
        order.recordDiagnosis(0, "Worn pads", Money.ZERO, MECHANIC, MONDAY);
        order.closeWithoutRepair(MECHANIC, at);
        return order;
    }

    private OrderId inDiagnosis(LocalDate dueDate) {
        RepairOrder order = accepted(MARIA, MONDAY, dueDate);
        order.startDiagnosis(MECHANIC, MONDAY.plusSeconds(60));
        orders().save(order);
        return order.id();
    }

    private RepairOrder readyOrder(LocalDate dueDate) {
        RepairOrder order = accepted(ANNA, MONDAY, dueDate);
        order.startDiagnosis(MECHANIC, MONDAY.plusSeconds(60));
        order.recordDiagnosis(0, "Nothing wrong", Money.ZERO, MECHANIC, MONDAY.plusSeconds(90));
        order.closeWithoutRepair(MECHANIC, MONDAY.plusSeconds(120));
        orders().save(order);
        return orders().get(order.id());
    }

    /** A ready order without work that costs the diagnosis fee of 500. */
    private RepairOrder charged(LocalDate dueDate) {
        RepairOrder order = accepted(ANNA, MONDAY, dueDate);
        order.startDiagnosis(MECHANIC, MONDAY.plusSeconds(60));
        order.recordDiagnosis(0, "Nothing wrong", new Money(500), MECHANIC, MONDAY.plusSeconds(90));
        order.closeWithoutRepair(MECHANIC, MONDAY.plusSeconds(120));
        orders().save(order);
        return orders().get(order.id());
    }

    private void handOver(RepairOrder order, Payment payment) {
        order.handOver(order.version(), payment, "Pays on Friday", FRONT_DESK, MONDAY.plusSeconds(180));
        orders().save(order);
    }

    private void pay(OrderId id, Payment payment) {
        RepairOrder order = orders().get(id);
        order.recordPayment(order.version(), payment);
        orders().save(order);
    }

    private static Payment payment(
            PaymentKind kind, long minor, PaymentMethod method, String receipt, String note, int seconds) {
        return new Payment(kind, new Money(minor), method, receipt, note, FRONT_DESK, MONDAY.plusSeconds(seconds));
    }

    /** A stored order of the customer, accepted by the front desk; later changes are saved over the stored version. */
    private RepairOrder accepted(Customer customer, SubjectId subject, Instant at, LocalDate dueDate) {
        RepairOrder order = RepairOrder.accept(
                orders().nextNumber(Year.of(2026)),
                customer.id(),
                subject,
                "Squeaky brakes",
                new IntakeNotes("Scratched frame", "Charger"),
                dueDate,
                LocalDate.ofInstant(at, ZoneOffset.UTC),
                FRONT_DESK,
                at);
        orders().save(order);
        return orders().get(order.id());
    }

    private BoardFilter filter(Set<OrderStatus> statuses, String words, Integer sequence, String phone) {
        return new BoardFilter(statuses, words, null, sequence, phone, TODAY, 10, 0);
    }

    private BoardFilter dueFilter(Set<OrderStatus> statuses, DueFilter due, int limit, int offset) {
        return new BoardFilter(statuses, null, null, null, null, TODAY, limit, offset, due, false);
    }

    private BoardFilter numberFilter(Integer year, int sequence) {
        return new BoardFilter(Set.of(), null, year, sequence, null, TODAY, 10, 0);
    }

    private List<Integer> sequences(BoardFilter filter) {
        return queries().board(filter).rows().stream()
                .map(row -> row.number().sequence())
                .sorted()
                .toList();
    }
}
