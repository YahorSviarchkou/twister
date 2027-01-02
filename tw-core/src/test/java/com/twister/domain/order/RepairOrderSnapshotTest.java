package com.twister.domain.order;

import static com.twister.domain.order.TestOrders.DUE;
import static com.twister.domain.order.TestOrders.FRONT_DESK;
import static com.twister.domain.order.TestOrders.MECHANIC;
import static com.twister.domain.order.TestOrders.NOW;
import static com.twister.domain.order.TestOrders.TODAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class RepairOrderSnapshotTest {

    @Test
    void restoredOrderHasTheSameStateAndNoEvents() {
        RepairOrder order = TestOrders.inProgress();
        WorkItem brakes = order.items().getFirst();
        order.changeWorkItem(brakes.id(), brakes.status(), WorkItemAction.START, order.version(), MECHANIC, NOW);

        RepairOrder restored = RepairOrder.restore(order.snapshot());

        assertEquals(order.snapshot(), restored.snapshot());
        assertEquals(OrderStatus.IN_PROGRESS, restored.status());
        assertEquals(WorkItemStatus.IN_PROGRESS, restored.item(brakes.id()).status());
        assertEquals(order.approval(), restored.approval());
        assertEquals(order.diagnosis(), restored.diagnosis());
        assertEquals(List.of(), restored.pullEvents());
    }

    @Test
    void restoresDueDateMovesInOrderAndCanAppendAnother() {
        RepairOrder order = TestOrders.accepted();
        LocalDate first = DUE.plusDays(1);
        LocalDate second = DUE.plusDays(2);
        order.changeDueDate(order.dueDate(), first, TODAY, FRONT_DESK, NOW);
        order.changeDueDate(order.dueDate(), second, TODAY, MECHANIC, NOW);
        RepairOrder.Snapshot snapshot = order.snapshot();

        RepairOrder restored = RepairOrder.restore(snapshot);

        assertEquals(snapshot, restored.snapshot());
        assertEquals(
                List.of(new DueDateMoved(DUE, first, FRONT_DESK, NOW), new DueDateMoved(first, second, MECHANIC, NOW)),
                restored.activities());
        assertEquals(List.of(), restored.pullEvents());
        List<OrderActivity> before = restored.activities();
        restored.changeDueDate(restored.dueDate(), DUE, TODAY, FRONT_DESK, NOW.plusSeconds(1));
        assertEquals(3, restored.activities().size());
        assertEquals(2, before.size());
        assertEquals(2, snapshot.activities().size());
    }

    @Test
    void restoresDueDateMovesAfterTheClockMovesBack() {
        RepairOrder order = TestOrders.accepted();
        LocalDate first = DUE.plusDays(1);
        LocalDate second = DUE.plusDays(2);
        Instant firstMoveAt = NOW.plusSeconds(60);
        Instant secondMoveAt = NOW.minusSeconds(60);
        order.changeDueDate(order.dueDate(), first, TODAY, FRONT_DESK, firstMoveAt);
        order.changeDueDate(order.dueDate(), second, TODAY, FRONT_DESK, secondMoveAt);
        RepairOrder.Snapshot snapshot = order.snapshot();

        RepairOrder restored = RepairOrder.restore(snapshot);

        assertEquals(second, restored.dueDate());
        assertEquals(
                List.of(
                        new DueDateMoved(DUE, first, FRONT_DESK, firstMoveAt),
                        new DueDateMoved(first, second, FRONT_DESK, secondMoveAt)),
                restored.activities());
    }

    // Issue 226: the clock ran days ahead at intake, was corrected, and the date moved before the recorded intake day.
    @Test
    void restoresADateMovedAfterTheClockWasCorrected() {
        LocalDate wrongToday = TODAY.plusDays(40);
        RepairOrder order = TestOrders.accepted(wrongToday.plusDays(1), NOW.plus(Duration.ofDays(40)), wrongToday);
        order.changeDueDate(order.dueDate(), TODAY.plusDays(2), TODAY, FRONT_DESK, NOW);

        assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());
    }

    @Test
    void aMoveThatCouldNotBeReadBackIsRefused() {
        RepairOrder order = TestOrders.accepted();

        var error = assertThrows(
                DomainException.class,
                () -> order.changeDueDate(
                        order.dueDate(), DUE.plusDays(1), TODAY, FRONT_DESK, NOW.plus(Duration.ofDays(60))));

        assertEquals("order.dueDate.past", error.messageKey());
        assertEquals(List.of(), order.activities());
    }

    // Stored before there was a limit: the proposal fits alone, but not with the work agreed on.
    @Test
    void aProposalThatNoLongerFitsIsNotApprovedButCanBeDeclined() {
        RepairOrder order = TestOrders.inProgress();
        WorkItem extra =
                order.proposeExtraWork(1L, new Money(100), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
        RepairOrder.Snapshot s = order.snapshot();
        List<WorkItem.Snapshot> items = s.items().stream()
                .map(item -> item.id().equals(extra.id())
                        ? new WorkItem.Snapshot(
                                item.id(), item.serviceTypeId(), Money.LIMIT, List.of(), null, item.history())
                        : item)
                .toList();
        RepairOrder stored = RepairOrder.restore(new RepairOrder.Snapshot(
                s.id(),
                s.number(),
                s.customerId(),
                s.subjectId(),
                s.complaint(),
                s.intake(),
                s.dueDate(),
                s.diagnosis(),
                s.approval(),
                items,
                s.history(),
                s.activities(),
                s.payments(),
                s.version()));

        var error = assertThrows(
                DomainException.class,
                () -> stored.approveExtraWork(extra.id(), ApprovalChannel.PHONE, "Anna", FRONT_DESK, NOW));

        assertEquals("money.tooLarge", error.messageKey());
        assertEquals(WorkItemStatus.PROPOSED, stored.item(extra.id()).status());
        stored.declineExtraWork(extra.id(), null, FRONT_DESK, NOW);
        assertEquals(WorkItemStatus.DECLINED, stored.item(extra.id()).status());
    }

    @Test
    void restoresTheEarlierVersionsOfADiagnosis() {
        RepairOrder order = TestOrders.diagnosed();
        DiagnosticReport first = order.diagnosis().orElseThrow();
        order.recordDiagnosis(1, "Bent rotor", new Money(700), FRONT_DESK, NOW.plusSeconds(5));

        RepairOrder restored = RepairOrder.restore(order.snapshot());

        assertEquals(List.of(new DiagnosisReplaced(first, FRONT_DESK, NOW.plusSeconds(5))), restored.activities());
    }

    @Test
    void tellingTheCustomerIsLoggedOnlyWhileTheVehicleWaits() {
        RepairOrder order = TestOrders.ready();
        order.pullEvents();
        order.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, NOW);

        assertEquals(List.of(new CustomerInformed(order.id(), FRONT_DESK, NOW)), order.pullEvents());

        assertEquals(
                List.of(new CustomerTold(ContactChannel.PHONE, FRONT_DESK, NOW)),
                RepairOrder.restore(order.snapshot()).activities());
        var error = assertThrows(
                DomainException.class,
                () -> TestOrders.inProgress().recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, NOW));
        assertEquals("order.contact.notReady", error.messageKey());
    }

    @Test
    void restoredOrderKeepsWorking() {
        RepairOrder restored = RepairOrder.restore(TestOrders.inProgress().snapshot());

        restored.items().forEach(item -> {
            restored.changeWorkItem(item.id(), item.status(), WorkItemAction.START, restored.version(), MECHANIC, NOW);
            restored.changeWorkItem(item.id(), item.status(), WorkItemAction.FINISH, restored.version(), MECHANIC, NOW);
        });

        assertEquals(OrderStatus.READY, restored.status());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 60})
    void restoresAnEstimateItemWhenTheClockStaysStillOrMovesBackBeforeSubmission(long seconds) {
        RepairOrder order = TestOrders.diagnosed();
        order.addWorkItem(1L, new Money(100), List.of(), MECHANIC, NOW.plusSeconds(seconds));
        order.submitEstimate(ApprovalPolicy.ALWAYS_ASK, FRONT_DESK, NOW);

        assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 60})
    void restoresAProposalWhenTheClockStaysStillOrMovesBackAfterEnteringRepair(long seconds) {
        RepairOrder order = TestOrders.inProgress();
        order.proposeExtraWork(
                1L, new Money(100), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW.minusSeconds(seconds));

        assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());
    }

    static Stream<Supplier<RepairOrder>> reachableOrders() {
        return Stream.of(
                TestOrders::accepted,
                TestOrders::inDiagnosis,
                TestOrders::diagnosed,
                TestOrders::awaitingApproval,
                TestOrders::inProgress,
                RepairOrderSnapshotTest::waitingForParts,
                TestOrders::ready,
                () -> {
                    RepairOrder order = TestOrders.ready();
                    order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.diagnosed();
                    order.closeWithoutRepair(FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.awaitingApproval();
                    order.declineEstimate(order.version(), "Too expensive", FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.awaitingApproval();
                    order.declineEstimate(order.version(), "Too expensive", FRONT_DESK, NOW);
                    order.returnToDiagnosis(order.version(), "Agreed after all", FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.awaitingApproval();
                    order.returnToDiagnosis(order.version(), "Wrong price", FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.ready();
                    order.recordCustomerTold(ContactChannel.PHONE, FRONT_DESK, NOW);
                    order.reopenWorkItem(
                            order.items().getFirst().id(), order.version(), "Brake still squeaks", MECHANIC, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.inDiagnosis();
                    order.cancel(order.version(), "Customer took the bike back", FRONT_DESK, NOW);
                    return order;
                },
                () -> {
                    RepairOrder order = TestOrders.inProgress();
                    WorkItem brakes = order.items().getFirst();
                    order.changeWorkItem(
                            brakes.id(), brakes.status(), WorkItemAction.START, order.version(), MECHANIC, NOW);
                    order.changeWorkItem(
                            brakes.id(), brakes.status(), WorkItemAction.FINISH, order.version(), MECHANIC, NOW);
                    order.cancel(order.version(), "Customer declined the rest", FRONT_DESK, NOW);
                    return order;
                });
    }

    @ParameterizedTest
    @MethodSource("reachableOrders")
    void restoresEveryOrderTheTransitionsCanReach(Supplier<RepairOrder> stage) {
        RepairOrder order = stage.get();

        assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());
    }

    @Test
    void keepsTheStoredVersion() {
        RepairOrder.Snapshot snapshot = TestOrders.accepted().snapshot();
        var stored = new RepairOrder.Snapshot(
                snapshot.id(),
                snapshot.number(),
                snapshot.customerId(),
                snapshot.subjectId(),
                snapshot.complaint(),
                IntakeNotes.NONE,
                snapshot.dueDate(),
                snapshot.diagnosis(),
                snapshot.approval(),
                snapshot.items(),
                snapshot.history(),
                snapshot.activities(),
                snapshot.payments(),
                5);

        assertEquals(5L, RepairOrder.restore(stored).version());
    }

    @Nested
    class InconsistentActivities {

        @Test
        void rejectsAGapBetweenMoves() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertInconsistent(withActivities(
                    base,
                    List.of(
                            new DueDateMoved(DUE.minusDays(3), DUE.minusDays(2), FRONT_DESK, NOW),
                            new DueDateMoved(DUE.minusDays(1), DUE, FRONT_DESK, NOW))));
        }

        @Test
        void rejectsAMoveIntoThePastOfItsOwnDay() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertInconsistent(withActivities(
                    base, List.of(new DueDateMoved(DUE.plusDays(90), DUE, FRONT_DESK, NOW.plus(Duration.ofDays(60))))));
        }

        @Test
        void rejectsAnEarlierDiagnosisWithoutACurrentOne() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();
            var earlier = new DiagnosticReport("Worn pads", Money.ZERO, MECHANIC, NOW);

            assertInconsistent(withActivities(base, List.of(new DiagnosisReplaced(earlier, MECHANIC, NOW))));
        }

        @Test
        void rejectsACustomerToldOfAnOrderThatWasNeverReady() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertInconsistent(withActivities(base, List.of(new CustomerTold(ContactChannel.PHONE, FRONT_DESK, NOW))));
        }

        @Test
        void rejectsALastMoveThatDoesNotMatchTheCurrentDueDate() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertInconsistent(withActivities(base, List.of(new DueDateMoved(DUE, DUE.plusDays(1), FRONT_DESK, NOW))));
        }
    }

    @Nested
    class BrokenHistory {

        @Test
        void orderHistoryMustStartAccepted() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertBroken(with(base, null, null, List.of(), orderHistory(OrderStatus.READY)));
        }

        @Test
        void orderHistoryMustNotSkipStatuses() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();

            assertBroken(
                    with(base, null, null, List.of(), orderHistory(OrderStatus.ACCEPTED, OrderStatus.HANDED_OVER)));
        }

        @Test
        void orderHistoryMustBeContinuous() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();
            var gap = List.of(
                    StatusChange.initial(OrderStatus.ACCEPTED, FRONT_DESK, NOW),
                    new StatusChange<>(OrderStatus.APPROVAL, OrderStatus.IN_PROGRESS, FRONT_DESK, NOW, null));

            assertBroken(with(base, null, null, List.of(), gap));
        }

        @Test
        void itemHistoryMustStartCreatedOrProposed() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();

            assertBroken(withItems(base, List.of(item(WorkItemStatus.DONE))));
        }

        @Test
        void itemHistoryMustNotSkipStatuses() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();

            assertBroken(withItems(base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.DONE))));
        }

        @Test
        void itemHistoryMustNotBeEmpty() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();
            WorkItem.Snapshot first = base.items().getFirst();

            assertBroken(withItems(
                    base,
                    List.of(new WorkItem.Snapshot(
                            first.id(), first.serviceTypeId(), first.labour(), first.parts(), null, List.of()))));
        }
    }

    @Nested
    class InconsistentOrder {

        @Test
        void itemIdsAreUnique() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();
            WorkItem.Snapshot first = base.items().getFirst();

            assertInconsistent(withItems(base, List.of(first, first)));
        }

        @Test
        void nothingIsDiagnosedOrPlannedBeforeTheDiagnosis() {
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();
            DiagnosticReport report = TestOrders.diagnosed().diagnosis().orElseThrow();

            assertInconsistent(with(base, report, null, List.of(), base.history()));
            assertInconsistent(with(base, null, null, List.of(item(WorkItemStatus.CREATED)), base.history()));
        }

        @Test
        void anEstimateNeedsTheDiagnosis() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();

            assertInconsistent(with(base, null, null, base.items(), base.history()));
        }

        @Test
        void approvalMatchesTheHistory() {
            RepairOrder.Snapshot inProgress = TestOrders.inProgress().snapshot();
            RepairOrder.Snapshot waiting = TestOrders.awaitingApproval().snapshot();

            assertInconsistent(
                    with(inProgress, inProgress.diagnosis(), null, inProgress.items(), inProgress.history()));
            assertInconsistent(
                    with(waiting, waiting.diagnosis(), inProgress.approval(), waiting.items(), waiting.history()));
        }

        @Test
        void aRepairedOrderIsNotBackInTheDiagnosis() {
            RepairOrder.Snapshot base = TestOrders.ready().snapshot();

            assertInconsistent(with(
                    base,
                    base.diagnosis(),
                    base.approval(),
                    List.of(),
                    orderHistory(
                            OrderStatus.ACCEPTED,
                            OrderStatus.DIAGNOSIS,
                            OrderStatus.APPROVAL,
                            OrderStatus.IN_PROGRESS,
                            OrderStatus.READY,
                            OrderStatus.DIAGNOSIS)));
        }

        @Test
        void itemsAreNotWorkedOnBeforeApproval() {
            RepairOrder.Snapshot base = TestOrders.awaitingApproval().snapshot();

            assertInconsistent(withItems(base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS))));
        }

        @Test
        void anOrderInWorkWithEveryItemDoneWouldBeStuck() {
            RepairOrder.Snapshot base = TestOrders.inProgress().snapshot();

            assertInconsistent(withItems(
                    base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS, WorkItemStatus.DONE))));
        }

        @Test
        void anOrderInProgressDoesNotHaveOnlyWaitingItems() {
            RepairOrder.Snapshot base = TestOrders.inProgress().snapshot();

            assertInconsistent(
                    withItems(base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.WAITING_FOR_PARTS))));
        }

        @Test
        void anOrderWaitingForPartsHasOnlyWaitingItems() {
            RepairOrder.Snapshot base = waitingForParts().snapshot();

            assertInconsistent(withItems(base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS))));
        }

        @Test
        void aReadyOrderHasNoOpenItems() {
            RepairOrder.Snapshot base = TestOrders.ready().snapshot();

            assertInconsistent(withItems(base, List.of(item(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS))));
        }

        @Test
        void extraWorkRequiresAnOrderThatReachedRepair() {
            var inDiagnosis = TestOrders.diagnosed().snapshot();
            var awaitingApproval = TestOrders.awaitingApproval().snapshot();
            RepairOrder cancelled = TestOrders.awaitingApproval();
            cancelled.cancel(cancelled.version(), "Customer declined the estimate", FRONT_DESK, NOW);

            assertInconsistent(withItems(inDiagnosis, List.of(item(WorkItemStatus.PROPOSED))));
            assertInconsistent(
                    withItems(awaitingApproval, List.of(item(WorkItemStatus.PROPOSED, WorkItemStatus.DECLINED))));
            assertInconsistent(
                    withItems(cancelled.snapshot(), List.of(item(WorkItemStatus.PROPOSED, WorkItemStatus.CANCELLED))));
        }

        @Test
        void extraWorkApprovalMustMatchTheTransitionAndItemTotal() {
            var inProgress = TestOrders.inProgress().snapshot();
            var approved = item(WorkItemStatus.PROPOSED, WorkItemStatus.CREATED);
            var recorded = new Approval(ApprovalChannel.PHONE, "Customer", approved.labour(), FRONT_DESK, NOW);

            assertInconsistent(withItems(inProgress, List.of(approved)));
            assertInconsistent(withItems(inProgress, List.of(withApproval(item(WorkItemStatus.PROPOSED), recorded))));
            assertInconsistent(withItems(inProgress, List.of(withApproval(item(WorkItemStatus.CREATED), recorded))));

            for (Approval mismatched : List.of(
                    new Approval(ApprovalChannel.PHONE, "Customer", new Money(99), FRONT_DESK, NOW),
                    new Approval(ApprovalChannel.PHONE, "Customer", approved.labour(), MECHANIC, NOW),
                    new Approval(
                            ApprovalChannel.PHONE, "Customer", approved.labour(), FRONT_DESK, NOW.plusSeconds(1)))) {
                assertInconsistent(withItems(inProgress, List.of(withApproval(approved, mismatched))));
            }

            var valid = withItems(inProgress, List.of(withApproval(approved, recorded)));
            assertEquals(valid, RepairOrder.restore(valid).snapshot());
        }

        @Test
        void automaticExtraWorkApprovalMustShareTheProposalActorAndTime() {
            var inProgress = TestOrders.inProgress().snapshot();
            var approved = item(WorkItemStatus.PROPOSED, WorkItemStatus.CREATED);

            for (var initial : List.of(
                    StatusChange.initial(WorkItemStatus.PROPOSED, MECHANIC, NOW),
                    StatusChange.initial(WorkItemStatus.PROPOSED, FRONT_DESK, NOW.minusSeconds(1)))) {
                var mismatched = new WorkItem.Snapshot(
                        approved.id(),
                        approved.serviceTypeId(),
                        approved.labour(),
                        approved.parts(),
                        Approval.automatic(approved.labour(), FRONT_DESK, NOW),
                        List.of(initial, approved.history().getLast()));

                assertInconsistent(withItems(inProgress, List.of(mismatched)));
            }
        }

        @Test
        void completedAndCancelledOrdersHaveNoPendingProposals() {
            RepairOrder ready = TestOrders.ready();
            var readySnapshot = ready.snapshot();
            ready.handOver(ready.version(), null, "Pays on Friday", FRONT_DESK, NOW);
            RepairOrder cancelled = TestOrders.inProgress();
            cancelled.cancel(cancelled.version(), "Customer took the bike back", FRONT_DESK, NOW);

            for (var snapshot : List.of(readySnapshot, ready.snapshot(), cancelled.snapshot())) {
                var items = new ArrayList<>(snapshot.items());
                items.add(item(WorkItemStatus.PROPOSED));
                assertInconsistent(withItems(snapshot, items));
            }
        }

        @Test
        void theDueDateIsRequired() {
            var error = assertThrows(
                    DomainException.class,
                    () -> RepairOrder.restore(withDueDate(TestOrders.accepted().snapshot(), null)));

            assertEquals("order.dueDate.missing", error.messageKey());
        }

        @Test
        void theDueDateIsNotBeforeTheIntakeDayInAnyZone() {
            // Accepted at 10:00 UTC on 5 December: still 4 December at UTC-12, so that day is possible somewhere.
            RepairOrder.Snapshot base = TestOrders.accepted().snapshot();
            LocalDate dayBefore = LocalDate.of(2026, 12, 4);

            assertEquals(
                    dayBefore, RepairOrder.restore(withDueDate(base, dayBefore)).dueDate());
            assertInconsistent(withDueDate(base, dayBefore.minusDays(1)));
        }
    }

    private static RepairOrder waitingForParts() {
        RepairOrder order = TestOrders.inProgress();
        order.items()
                .forEach(item -> order.changeWorkItem(
                        item.id(), item.status(), WorkItemAction.WAIT_FOR_PARTS, order.version(), MECHANIC, NOW));
        return order;
    }

    private static void assertBroken(RepairOrder.Snapshot snapshot) {
        var error = assertThrows(DomainException.class, () -> RepairOrder.restore(snapshot));
        assertEquals("history.broken", error.messageKey());
    }

    private static void assertInconsistent(RepairOrder.Snapshot snapshot) {
        var error = assertThrows(DomainException.class, () -> RepairOrder.restore(snapshot));
        assertEquals("order.restore.invalid", error.messageKey());
    }

    private static RepairOrder.Snapshot withDueDate(RepairOrder.Snapshot base, LocalDate dueDate) {
        return withDueDateAndActivities(base, dueDate, base.activities());
    }

    private static RepairOrder.Snapshot withActivities(RepairOrder.Snapshot base, List<OrderActivity> activities) {
        return withDueDateAndActivities(base, base.dueDate(), activities);
    }

    private static RepairOrder.Snapshot withDueDateAndActivities(
            RepairOrder.Snapshot base, LocalDate dueDate, List<OrderActivity> activities) {
        return new RepairOrder.Snapshot(
                base.id(),
                base.number(),
                base.customerId(),
                base.subjectId(),
                base.complaint(),
                IntakeNotes.NONE,
                dueDate,
                base.diagnosis(),
                base.approval(),
                base.items(),
                base.history(),
                activities,
                base.payments(),
                base.version());
    }

    private static RepairOrder.Snapshot withItems(RepairOrder.Snapshot base, List<WorkItem.Snapshot> items) {
        return with(base, base.diagnosis(), base.approval(), items, base.history());
    }

    private static RepairOrder.Snapshot with(
            RepairOrder.Snapshot base,
            DiagnosticReport diagnosis,
            Approval approval,
            List<WorkItem.Snapshot> items,
            List<StatusChange<OrderStatus>> history) {
        return new RepairOrder.Snapshot(
                base.id(),
                base.number(),
                base.customerId(),
                base.subjectId(),
                base.complaint(),
                IntakeNotes.NONE,
                base.dueDate(),
                diagnosis,
                approval,
                items,
                history,
                base.activities(),
                base.payments(),
                base.version());
    }

    private static List<StatusChange<OrderStatus>> orderHistory(OrderStatus... statuses) {
        return history(statuses);
    }

    private static WorkItem.Snapshot item(WorkItemStatus... statuses) {
        return new WorkItem.Snapshot(WorkItemId.newId(), 1L, new Money(100), List.of(), null, history(statuses));
    }

    private static WorkItem.Snapshot withApproval(WorkItem.Snapshot item, Approval approval) {
        return new WorkItem.Snapshot(
                item.id(), item.serviceTypeId(), item.labour(), item.parts(), approval, item.history());
    }

    private static <S> List<StatusChange<S>> history(S[] statuses) {
        List<StatusChange<S>> history = new ArrayList<>();
        history.add(StatusChange.initial(statuses[0], FRONT_DESK, NOW));
        for (int i = 1; i < statuses.length; i++) {
            history.add(new StatusChange<>(statuses[i - 1], statuses[i], FRONT_DESK, NOW, null));
        }
        return history;
    }
}
