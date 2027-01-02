package com.twister.domain.order;

import static com.twister.domain.order.TestOrders.DUE;
import static com.twister.domain.order.TestOrders.FRONT_DESK;
import static com.twister.domain.order.TestOrders.MECHANIC;
import static com.twister.domain.order.TestOrders.NOW;
import static com.twister.domain.order.TestOrders.THRESHOLD_1000;
import static com.twister.domain.order.TestOrders.TODAY;
import static com.twister.domain.order.TestOrders.addBrakeJob;
import static com.twister.domain.order.TestOrders.addTuneUp;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainEvent;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.domain.shared.fsm.GuardViolationException;
import com.twister.domain.shared.fsm.IllegalTransitionException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class RepairOrderTest {

    private static List<OrderStatus> statuses(RepairOrder order) {
        return order.history().stream().map(StatusChange::to).toList();
    }

    /** The order as loaded from storage after {@code saves} saves, the version a card shows with it. */
    private static RepairOrder stored(RepairOrder order, long saves) {
        RepairOrder.Snapshot s = order.snapshot();
        return RepairOrder.restore(new RepairOrder.Snapshot(
                s.id(),
                s.number(),
                s.customerId(),
                s.subjectId(),
                s.complaint(),
                IntakeNotes.NONE,
                s.dueDate(),
                s.diagnosis(),
                s.approval(),
                s.items(),
                s.history(),
                s.activities(),
                s.payments(),
                saves));
    }

    private static void move(RepairOrder order, WorkItem item, WorkItemAction... actions) {
        for (WorkItemAction action : actions) {
            order.changeWorkItem(item.id(), item.status(), action, order.version(), MECHANIC, NOW);
        }
    }

    @Nested
    class Intake {

        @Test
        void startsAcceptedWithOneHistoryEntryAndAnEvent() {
            RepairOrder order = TestOrders.accepted();

            assertEquals(OrderStatus.ACCEPTED, order.status());
            assertEquals(List.of(StatusChange.initial(OrderStatus.ACCEPTED, FRONT_DESK, NOW)), order.history());
            assertEquals(
                    List.of(new OrderAccepted(
                            order.id(), order.number(), order.customerId(), order.subjectId(), DUE, NOW)),
                    order.pullEvents());
            assertEquals("Rear brake squeaks", order.complaint());
            assertEquals(DUE, order.dueDate());
            assertEquals(0L, order.version());
            assertEquals(Set.of(OrderAction.START_DIAGNOSIS, OrderAction.CANCEL), order.availableActions());
        }

        @Test
        void complaintMayBeEmptyButNotMissing() {
            var error = assertThrows(
                    DomainException.class,
                    () -> RepairOrder.accept(
                            new OrderNumber(2026, 1),
                            TestOrders.accepted().customerId(),
                            TestOrders.accepted().subjectId(),
                            null,
                            IntakeNotes.NONE,
                            DUE,
                            TODAY,
                            FRONT_DESK,
                            NOW));

            assertEquals("order.complaint.missing", error.messageKey());
            assertEquals(
                    "",
                    RepairOrder.accept(
                                    new OrderNumber(2026, 2),
                                    TestOrders.accepted().customerId(),
                                    TestOrders.accepted().subjectId(),
                                    "",
                                    IntakeNotes.NONE,
                                    DUE,
                                    TODAY,
                                    FRONT_DESK,
                                    NOW)
                            .complaint());
        }

        @Test
        void dueDateIsRequiredAndMayBeToday() {
            var missing = assertThrows(DomainException.class, () -> acceptDueOn(null));

            assertEquals("order.dueDate.missing", missing.messageKey());
            assertEquals(TODAY, acceptDueOn(TODAY).dueDate());
        }

        @Test
        void dueDateIsNotBeforeTheIntakeDay() {
            var error = assertThrows(DomainException.class, () -> acceptDueOn(TODAY.minusDays(1)));

            assertEquals("order.dueDate.past", error.messageKey());
        }

        private static RepairOrder acceptDueOn(LocalDate dueDate) {
            return RepairOrder.accept(
                    new OrderNumber(2026, 3),
                    TestOrders.accepted().customerId(),
                    TestOrders.accepted().subjectId(),
                    "Flat tyre",
                    IntakeNotes.NONE,
                    dueDate,
                    TODAY,
                    FRONT_DESK,
                    NOW);
        }

        @Test
        void pullingEventsForgetsThem() {
            RepairOrder order = TestOrders.accepted();

            order.pullEvents();

            assertEquals(List.of(), order.pullEvents());
        }
    }

    @Nested
    class Diagnosis {

        @Test
        void diagnosisCanBeReplacedWhileDiagnosing() {
            RepairOrder order = TestOrders.diagnosed();

            order.recordDiagnosis(1, "Worn pads and a bent rotor", new Money(700), MECHANIC, NOW);

            DiagnosticReport report = order.diagnosis().orElseThrow();
            assertEquals("Worn pads and a bent rotor", report.findings());
            assertEquals(new Money(700), report.fee());
            assertEquals(MECHANIC, report.diagnosedBy());
        }

        @Test
        void theSameDiagnosisAgainChangesNothing() {
            RepairOrder order = TestOrders.diagnosed();
            DiagnosticReport first = order.diagnosis().orElseThrow();
            order.pullEvents();

            order.recordDiagnosis(1, first.findings(), first.fee(), FRONT_DESK, NOW.plusSeconds(5));

            assertEquals(first, order.diagnosis().orElseThrow());
            assertEquals(List.of(), order.activities());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void aDiagnosisIsNotRecordedOverOneTheMechanicHasNotSeen() {
            RepairOrder order = TestOrders.inDiagnosis();
            assertEquals(0, order.diagnosisVersion());
            order.recordDiagnosis(0, "Worn pads", new Money(500), MECHANIC, NOW);
            order.recordDiagnosis(1, "Worn pads and a bent rotor", new Money(700), FRONT_DESK, NOW);
            assertEquals(2, order.diagnosisVersion());
            var before = order.snapshot();

            for (int seen : new int[] {0, 1}) {
                var refused = assertThrows(
                        DomainException.class,
                        () -> order.recordDiagnosis(seen, "Worn pads, loose spokes", Money.ZERO, MECHANIC, NOW));
                assertEquals("order.diagnosis.changed", refused.messageKey());
            }

            assertEquals(before, order.snapshot());
            assertEquals(2, RepairOrder.restore(before).diagnosisVersion());
        }

        // Issue 225: items that each fit came to a sum that could not be read back.
        @Test
        void chargesBeyondTheLimitAreRefusedBeforeTheyAreAdded() {
            RepairOrder order = TestOrders.diagnosed();
            Money half = new Money(Money.LIMIT.minor() / 2);
            WorkItem first = order.addWorkItem(1L, half, List.of(), MECHANIC, NOW);
            var before = order.snapshot();
            var huge = new Money(Long.MAX_VALUE);

            assertTooLarge(() -> order.addWorkItem(1L, half.plus(new Money(1_000)), List.of(), MECHANIC, NOW));
            assertTooLarge(() -> order.addWorkItem(1L, huge, List.of(), MECHANIC, NOW));
            assertTooLarge(() -> order.addWorkItem(
                    1L, Money.ZERO, List.of(new PartLine(1L, 10_000, new Money(Long.MAX_VALUE / 2))), MECHANIC, NOW));
            assertTooLarge(() -> order.recordDiagnosis(1, "Worn pads", half.plus(new Money(1)), MECHANIC, NOW));
            assertTooLarge(() -> order.recordPayment(
                    order.version(),
                    new Payment(PaymentKind.PAYMENT, huge, PaymentMethod.CASH, null, null, FRONT_DESK, NOW)));
            assertEquals(before, order.snapshot());

            // A cancelled item no longer counts.
            order.changeWorkItem(first.id(), first.status(), WorkItemAction.CANCEL, order.version(), MECHANIC, NOW);
            order.addWorkItem(1L, half.plus(new Money(1_000)), List.of(), MECHANIC, NOW);
        }

        @Test
        void oneItemTakesALimitedQuantityOfAPart() {
            RepairOrder order = TestOrders.diagnosed();
            var tooMany = List.of(new PartLine(1L, PartLine.MAX_QUANTITY + 1, new Money(1)));

            var error = assertThrows(
                    DomainException.class, () -> order.addWorkItem(1L, Money.ZERO, tooMany, MECHANIC, NOW));

            assertEquals("workItem.part.quantity.tooLarge", error.messageKey());
        }

        private static void assertTooLarge(Executable change) {
            assertEquals(
                    "money.tooLarge",
                    assertThrows(DomainException.class, change).messageKey());
        }

        @Test
        void diagnosisIsLockedAtIntakeAndItemsAreLockedAfterRepair() {
            RepairOrder accepted = TestOrders.accepted();
            RepairOrder ready = TestOrders.ready();

            var diagnosis = assertThrows(
                    DomainException.class, () -> accepted.recordDiagnosis(0, "x", Money.ZERO, MECHANIC, NOW));
            var items = assertThrows(DomainException.class, () -> addTuneUp(ready));

            assertEquals("order.diagnosis.locked", diagnosis.messageKey());
            assertEquals("order.items.locked", items.messageKey());
        }

        @Test
        void workItemNeedsAServiceLabourAndParts() {
            RepairOrder order = TestOrders.diagnosed();

            var service = assertThrows(
                    DomainException.class, () -> order.addWorkItem(0L, Money.ZERO, List.of(), MECHANIC, NOW));
            var labour =
                    assertThrows(DomainException.class, () -> order.addWorkItem(1L, null, List.of(), MECHANIC, NOW));
            var parts =
                    assertThrows(DomainException.class, () -> order.addWorkItem(1L, Money.ZERO, null, MECHANIC, NOW));

            assertEquals("workItem.serviceType.invalid", service.messageKey());
            assertEquals("workItem.labour.missing", labour.messageKey());
            assertEquals("workItem.parts.missing", parts.messageKey());
            assertEquals(List.of(), order.items());
        }

        @Test
        void estimateNeedsADiagnosisAndItems() {
            RepairOrder undiagnosed = TestOrders.inDiagnosis();
            addTuneUp(undiagnosed);
            RepairOrder empty = TestOrders.diagnosed();

            var noDiagnosis = assertThrows(
                    GuardViolationException.class,
                    () -> undiagnosed.submitEstimate(ApprovalPolicy.ALWAYS_ASK, FRONT_DESK, NOW));
            var noItems = assertThrows(
                    GuardViolationException.class,
                    () -> empty.submitEstimate(ApprovalPolicy.ALWAYS_ASK, FRONT_DESK, NOW));

            assertEquals("order.diagnosis.missing", noDiagnosis.reason());
            assertEquals("order.estimate.empty", noItems.reason());
            assertEquals(OrderStatus.DIAGNOSIS, empty.status());
        }

        @Test
        void closesWithoutRepairWhenNothingIsToBeDone() {
            RepairOrder order = TestOrders.diagnosed();
            assertEquals(Set.of(OrderAction.CLOSE_WITHOUT_REPAIR, OrderAction.CANCEL), order.availableActions());

            order.closeWithoutRepair(FRONT_DESK, NOW);
            order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW);

            assertEquals(
                    List.of(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, OrderStatus.READY, OrderStatus.HANDED_OVER),
                    statuses(order));
        }

        @Test
        void cannotCloseWithoutRepairWhenWorkIsPlanned() {
            RepairOrder order = TestOrders.diagnosed();
            addTuneUp(order);

            var error = assertThrows(GuardViolationException.class, () -> order.closeWithoutRepair(FRONT_DESK, NOW));

            assertEquals("order.items.notEmpty", error.reason());
        }
    }

    @Nested
    class Estimate {

        @Test
        void estimateTotalCoversActiveItemsOnly() {
            RepairOrder order = TestOrders.diagnosed();
            addBrakeJob(order);
            WorkItem tuneUp = addTuneUp(order);
            assertEquals(new Money(2_900), order.estimateTotal());

            move(order, tuneUp, WorkItemAction.CANCEL);

            assertEquals(new Money(2_300), order.estimateTotal());
        }

        @Test
        void aDeclinedEstimateCancelsItsItemsAndLeavesTheVehicleToBeHandedBack() {
            RepairOrder order = TestOrders.awaitingApproval();
            assertTrue(order.availableActions().contains(OrderAction.DECLINE_ESTIMATE));
            Money fee = order.diagnosis().orElseThrow().fee();

            var noReason = assertThrows(
                    DomainException.class, () -> order.declineEstimate(order.version(), " ", FRONT_DESK, NOW));
            assertEquals("order.decline.reason", noReason.messageKey());
            assertEquals(OrderStatus.APPROVAL, order.status());

            order.declineEstimate(order.version(), "Too expensive", FRONT_DESK, NOW);

            assertEquals(OrderStatus.READY, order.status());
            assertEquals("Too expensive", order.history().getLast().note());
            assertTrue(order.items().stream().allMatch(item -> item.status() == WorkItemStatus.CANCELLED));
            assertEquals(Money.ZERO, order.estimateTotal());
            assertEquals(fee, order.diagnosis().orElseThrow().fee());
            assertTrue(order.approval().isEmpty());
            assertEquals(Set.of(OrderAction.RETURN_TO_DIAGNOSIS, OrderAction.HAND_OVER), order.availableActions());
        }

        @Test
        void submittingAboveTheThresholdWaitsForTheCustomer() {
            RepairOrder order = TestOrders.diagnosed();
            addBrakeJob(order);
            order.pullEvents();

            order.submitEstimate(THRESHOLD_1000, FRONT_DESK, NOW);

            assertEquals(OrderStatus.APPROVAL, order.status());
            assertTrue(order.approval().isEmpty());
            assertEquals(
                    List.of(
                            new OrderStatusChanged(
                                    order.id(), OrderStatus.DIAGNOSIS, OrderStatus.APPROVAL, FRONT_DESK, NOW),
                            new EstimateReady(order.id(), new Money(2_300), NOW)),
                    order.pullEvents());
        }

        @Test
        void submittingBelowTheThresholdApprovesAtOnce() {
            RepairOrder order = TestOrders.diagnosed();
            addTuneUp(order);
            order.pullEvents();

            order.submitEstimate(THRESHOLD_1000, FRONT_DESK, NOW);

            Approval approval = order.approval().orElseThrow();
            assertEquals(ApprovalChannel.AUTOMATIC, approval.channel());
            assertEquals(new Money(600), approval.total());
            assertEquals(
                    List.of(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, OrderStatus.APPROVAL, OrderStatus.IN_PROGRESS),
                    statuses(order));
            List<DomainEvent> events = order.pullEvents();
            assertFalse(events.stream().anyMatch(EstimateReady.class::isInstance), "nobody needs to call");
            assertEquals(new EstimateApproved(order.id(), approval, NOW), events.getLast());
        }

        @Test
        void submittingNeedsAPolicyBeforeAnythingChanges() {
            RepairOrder order = TestOrders.diagnosed();
            addTuneUp(order);

            assertThrows(NullPointerException.class, () -> order.submitEstimate(null, FRONT_DESK, NOW));

            assertEquals(OrderStatus.DIAGNOSIS, order.status());
        }

        @Test
        void customerApprovesByPhone() {
            RepairOrder order = TestOrders.awaitingApproval();

            order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW);

            Approval approval = order.approval().orElseThrow();
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            assertEquals("Ivan Petrov", approval.approvedBy());
            assertEquals(new Money(2_900), approval.total());
            assertEquals(FRONT_DESK, approval.recordedBy());
        }

        @Test
        void anApprovalOfTheEstimateAsShownIsRefusedAfterAnItemWasCancelled() {
            // The dialog showed the whole estimate at version 1; one job was cancelled and saved meanwhile.
            RepairOrder changed = stored(TestOrders.awaitingApproval(), 1);
            WorkItem first = changed.items().getFirst();
            changed.changeWorkItem(first.id(), first.status(), WorkItemAction.CANCEL, 1, FRONT_DESK, NOW);
            RepairOrder order = stored(changed, 2);
            var before = order.snapshot();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.approveEstimate(1, ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertTrue(order.approval().isEmpty());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void staffCannotRecordAnAutomaticApproval() {
            RepairOrder order = TestOrders.awaitingApproval();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.approveEstimate(order.version(), ApprovalChannel.AUTOMATIC, null, FRONT_DESK, NOW));

            assertEquals("order.approval.channel", error.messageKey());
        }

        @Test
        void rejectedApprovalLeavesTheOrderUntouched() {
            RepairOrder order = TestOrders.diagnosed();
            addTuneUp(order);
            order.pullEvents();

            assertThrows(
                    IllegalTransitionException.class,
                    () -> order.approveEstimate(
                            order.version(), ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW));

            assertTrue(order.approval().isEmpty());
            assertEquals(OrderStatus.DIAGNOSIS, order.status());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void customerApprovesPartOfTheEstimate() {
            RepairOrder order = TestOrders.awaitingApproval();
            WorkItem tuneUp = order.items().getLast();

            move(order, tuneUp, WorkItemAction.CANCEL);
            order.approveEstimate(order.version(), ApprovalChannel.IN_PERSON, "Ivan Petrov", FRONT_DESK, NOW);

            assertEquals(new Money(2_300), order.approval().orElseThrow().total());
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
        }

        @Test
        void approvalNeedsSomethingToApprove() {
            RepairOrder order = TestOrders.awaitingApproval();
            order.items().forEach(item -> move(order, item, WorkItemAction.CANCEL));

            var error = assertThrows(
                    GuardViolationException.class,
                    () -> order.approveEstimate(
                            order.version(), ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW));

            assertEquals("order.estimate.empty", error.reason());
            assertEquals(
                    Set.of(OrderAction.RETURN_TO_DIAGNOSIS, OrderAction.DECLINE_ESTIMATE, OrderAction.CANCEL),
                    order.availableActions());
        }

        @Test
        void anOrderInApprovalCanStillBeCancelled() {
            RepairOrder order = TestOrders.awaitingApproval();

            order.cancel(order.version(), "Accepted twice by mistake", FRONT_DESK, NOW);

            assertEquals(OrderStatus.CANCELLED, order.status());
            assertEquals("Accepted twice by mistake", order.history().getLast().note());
            assertTrue(order.items().stream().noneMatch(WorkItem::isActive));
        }
    }

    @Nested
    class Repair {

        @Test
        void workActionsNeedAnOrderInWork() {
            RepairOrder order = TestOrders.awaitingApproval();
            WorkItem item = order.items().getFirst();

            var error = assertThrows(DomainException.class, () -> move(order, item, WorkItemAction.START));

            assertEquals("order.items.notInWork", error.messageKey());
            assertEquals(Set.of(WorkItemAction.CANCEL), order.availableActions(item.id()));
        }

        @Test
        void orderIsReadyWhenEveryActiveItemIsDone() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            WorkItem tuneUp = order.items().getLast();

            move(order, brakes, WorkItemAction.START, WorkItemAction.FINISH);
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            move(order, tuneUp, WorkItemAction.CANCEL);

            assertEquals(OrderStatus.READY, order.status());
            assertEquals(Set.of(OrderAction.HAND_OVER), order.availableActions());
            assertEquals(Set.of(WorkItemAction.REOPEN), order.availableActions(brakes.id()));
        }

        @Test
        void orderWaitsWhileEveryOpenItemWaitsForParts() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            WorkItem tuneUp = order.items().getLast();

            move(order, tuneUp, WorkItemAction.START, WorkItemAction.FINISH);
            move(order, brakes, WorkItemAction.WAIT_FOR_PARTS);
            assertEquals(OrderStatus.WAITING_FOR_PARTS, order.status());
            assertEquals(Set.of(OrderAction.CANCEL), order.availableActions());

            move(order, brakes, WorkItemAction.PARTS_ARRIVED);
            assertEquals(OrderStatus.IN_PROGRESS, order.status());

            move(order, brakes, WorkItemAction.FINISH);
            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void orderKeepsWorkingWhileSomeItemCanProceed() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();

            move(order, brakes, WorkItemAction.WAIT_FOR_PARTS);

            assertEquals(OrderStatus.IN_PROGRESS, order.status());
        }

        @Test
        void itemCanWaitForPartsAfterTheWorkStarted() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            WorkItem tuneUp = order.items().getLast();
            move(order, tuneUp, WorkItemAction.START, WorkItemAction.FINISH);

            move(order, brakes, WorkItemAction.START, WorkItemAction.WAIT_FOR_PARTS);

            assertEquals(OrderStatus.WAITING_FOR_PARTS, order.status());
            assertEquals(
                    WorkItemStatus.WAITING_FOR_PARTS, order.item(brakes.id()).status());
        }

        @Test
        void cancellingTheLastWaitingItemMakesTheOrderReady() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            WorkItem tuneUp = order.items().getLast();
            move(order, tuneUp, WorkItemAction.START, WorkItemAction.FINISH);
            move(order, brakes, WorkItemAction.WAIT_FOR_PARTS);

            move(order, brakes, WorkItemAction.CANCEL);

            assertEquals(
                    List.of(OrderStatus.WAITING_FOR_PARTS, OrderStatus.IN_PROGRESS, OrderStatus.READY),
                    statuses(order)
                            .subList(statuses(order).size() - 3, statuses(order).size()));
        }

        @Test
        void cancellingEveryItemDuringRepairMakesTheOrderReady() {
            RepairOrder order = TestOrders.inProgress();

            order.items().forEach(item -> move(order, item, WorkItemAction.CANCEL));

            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void itemEventsNameTheOrderAndTheItem() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            order.pullEvents();

            move(order, brakes, WorkItemAction.START);

            assertEquals(
                    List.of(new WorkItemStatusChanged(
                            order.id(),
                            brakes.id(),
                            WorkItemStatus.CREATED,
                            WorkItemStatus.IN_PROGRESS,
                            MECHANIC,
                            NOW)),
                    order.pullEvents());
        }

        @Test
        void aCancellationOfAProposalIsRejectedAfterTheCustomerApprovesIt() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem extra =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            order.approveExtraWork(extra.id(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeWorkItem(
                            extra.id(),
                            WorkItemStatus.PROPOSED,
                            WorkItemAction.CANCEL,
                            order.version(),
                            MECHANIC,
                            NOW));

            assertEquals("order.workItem.stale", error.messageKey());
            assertEquals(WorkItemStatus.CREATED, extra.status());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void anItemCancellationSeenDuringApprovalIsRejectedAfterTheEstimateIsApproved() {
            // The card showed the order in approval at version 1 with the brake job created.
            RepairOrder seen = stored(TestOrders.awaitingApproval(), 1);
            WorkItem brakes = seen.items().getFirst();
            // Meanwhile the estimate was approved: the order is in work, the item still created.
            RepairOrder order = stored(seen, 2);
            order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            order = stored(order, 2);
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            assertEquals(WorkItemStatus.CREATED, order.item(brakes.id()).status());
            var before = order.snapshot();
            RepairOrder current = order;

            var error = assertThrows(
                    DomainException.class,
                    () -> current.changeWorkItem(
                            brakes.id(), WorkItemStatus.CREATED, WorkItemAction.CANCEL, 1, FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, current.snapshot());
            assertEquals(List.of(), current.pullEvents());
        }

        @Test
        void anItemCancellationOnTheShownVersionGoesThrough() {
            RepairOrder order = stored(TestOrders.awaitingApproval(), 3);
            WorkItem brakes = order.items().getFirst();

            order.changeWorkItem(brakes.id(), WorkItemStatus.CREATED, WorkItemAction.CANCEL, 3, FRONT_DESK, NOW);

            assertEquals(WorkItemStatus.CANCELLED, order.item(brakes.id()).status());
        }

        @Test
        void workActionsCheckOnlyTheItemStatusNotTheOrderVersion() {
            // Another item moved meanwhile; starting this one is still what the mechanic saw.
            RepairOrder order = stored(TestOrders.inProgress(), 5);
            WorkItem brakes = order.items().getFirst();

            order.changeWorkItem(brakes.id(), WorkItemStatus.CREATED, WorkItemAction.START, 4, MECHANIC, NOW);

            assertEquals(WorkItemStatus.IN_PROGRESS, order.item(brakes.id()).status());
        }

        @Test
        void unknownItemIsRejected() {
            RepairOrder order = TestOrders.inProgress();
            WorkItemId unknown = WorkItemId.newId();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeWorkItem(
                            unknown, WorkItemStatus.CREATED, WorkItemAction.START, order.version(), MECHANIC, NOW));

            assertEquals("order.item.notFound", error.messageKey());
        }
    }

    @Nested
    class Cancellation {

        @Test
        void cancelsOpenItemsAndKeepsDoneOnes() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            WorkItem tuneUp = order.items().getLast();
            move(order, tuneUp, WorkItemAction.START, WorkItemAction.FINISH);
            move(order, brakes, WorkItemAction.START);

            order.cancel(order.version(), "Customer took the bike back", FRONT_DESK, NOW);

            assertEquals(OrderStatus.CANCELLED, order.status());
            assertEquals(WorkItemStatus.CANCELLED, order.item(brakes.id()).status());
            assertEquals(WorkItemStatus.DONE, order.item(tuneUp.id()).status());
            assertEquals(
                    "Customer took the bike back",
                    order.item(brakes.id()).history().getLast().note());
            assertEquals(Set.of(), order.availableActions());
        }

        @Test
        void aCancellationFromTheEstimateIsRejectedAfterApproval() {
            // Seen in approval at version 1; the approval was saved meanwhile.
            RepairOrder approved = stored(TestOrders.awaitingApproval(), 1);
            approved.approveEstimate(approved.version(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            RepairOrder order = stored(approved, 2);
            var before = order.snapshot();

            var error = assertThrows(
                    DomainException.class, () -> order.cancel(1, "Customer declined the estimate", FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void aCancellationIsRejectedAfterExtraWorkWasApprovedInTheSameStatus() {
            // Seen in progress at version 1; extra work was proposed and approved meanwhile, the status stayed.
            RepairOrder changed = stored(TestOrders.inProgress(), 1);
            WorkItem extra =
                    changed.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            changed.approveExtraWork(extra.id(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            RepairOrder order = stored(changed, 3);
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            var before = order.snapshot();

            var error = assertThrows(
                    DomainException.class, () -> order.cancel(1, "Customer took the bike back", FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void needsAReason() {
            RepairOrder order = TestOrders.accepted();

            var missing =
                    assertThrows(DomainException.class, () -> order.cancel(order.version(), null, FRONT_DESK, NOW));
            var blank = assertThrows(DomainException.class, () -> order.cancel(order.version(), " ", FRONT_DESK, NOW));

            assertEquals("order.cancel.reason", missing.messageKey());
            assertEquals("order.cancel.reason", blank.messageKey());
        }

        @Test
        void readyOrderCannotBeCancelled() {
            RepairOrder order = TestOrders.ready();

            assertThrows(
                    IllegalTransitionException.class,
                    () -> order.cancel(order.version(), "Changed mind", FRONT_DESK, NOW));
            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void itemsOfAReadyOrderAreLocked() {
            RepairOrder order = TestOrders.ready();
            WorkItem item = order.items().getFirst();

            var error = assertThrows(DomainException.class, () -> move(order, item, WorkItemAction.CANCEL));

            assertEquals("order.items.locked", error.messageKey());
        }
    }

    @Nested
    class ExtraWork {

        @Test
        void proposalsRequireAnOrderInRepair() {
            for (RepairOrder order :
                    List.of(TestOrders.diagnosed(), TestOrders.awaitingApproval(), TestOrders.ready())) {
                var before = order.snapshot();
                order.pullEvents();

                var error = assertThrows(
                        DomainException.class,
                        () -> order.proposeExtraWork(8L, new Money(600), List.of(), THRESHOLD_1000, MECHANIC, NOW));

                assertEquals("order.extraWork.notInWork", error.messageKey());
                assertEquals(before, order.snapshot());
                assertEquals(List.of(), order.pullEvents());
            }
        }

        @Test
        void extraWorkMayBeProposedWhileWaitingForParts() {
            RepairOrder order = TestOrders.inProgress();
            order.items().forEach(item -> move(order, item, WorkItemAction.WAIT_FOR_PARTS));
            assertEquals(OrderStatus.WAITING_FOR_PARTS, order.status());

            WorkItem extra =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);

            assertEquals(WorkItemStatus.PROPOSED, extra.status());
        }

        @Test
        void pendingProposalBlocksTheFinishGuardAfterTheActiveWorkIsDone() {
            RepairOrder order = TestOrders.inProgress();
            List<WorkItem> original = order.items();
            WorkItem extra =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            original.forEach(item -> {
                move(order, item, WorkItemAction.START);
                move(order, item, WorkItemAction.FINISH);
            });

            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            assertThrows(
                    DomainException.class,
                    () -> OrderTransitions.MACHINE.fire(order, order.status(), OrderAction.FINISH));
            assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());

            order.declineExtraWork(extra.id(), null, FRONT_DESK, NOW);
            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void decisionsRequireAnOrderInRepairAndAnUndecidedProposal() {
            RepairOrder awaiting = TestOrders.awaitingApproval();
            WorkItemId estimateItem = awaiting.items().getFirst().id();
            var notInWork = assertThrows(
                    DomainException.class, () -> awaiting.declineExtraWork(estimateItem, null, FRONT_DESK, NOW));
            assertEquals("order.extraWork.notInWork", notInWork.messageKey());

            RepairOrder order = TestOrders.inProgress();
            WorkItem extra =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            order.declineExtraWork(extra.id(), null, FRONT_DESK, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var resolved = assertThrows(
                    DomainException.class,
                    () -> order.approveExtraWork(extra.id(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW));
            assertEquals("order.extraWork.notProposed", resolved.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void cannotRecordAutomaticApprovalManually() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem extra =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.approveExtraWork(extra.id(), ApprovalChannel.AUTOMATIC, null, FRONT_DESK, NOW));
            assertEquals("order.approval.channel", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void cancellingTheOrderCancelsPendingProposalsAndKeepsApprovedItemHistory() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem pending =
                    order.proposeExtraWork(8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            WorkItem approved = order.proposeExtraWork(8L, new Money(600), List.of(), THRESHOLD_1000, MECHANIC, NOW);
            order.pullEvents();

            order.cancel(order.version(), "Customer collected the vehicle", FRONT_DESK, NOW);

            assertEquals(WorkItemStatus.CANCELLED, pending.status());
            assertEquals(WorkItemStatus.CANCELLED, approved.status());
            assertEquals(Optional.of(Approval.automatic(new Money(600), MECHANIC, NOW)), approved.approval());
            assertTrue(order.pullEvents()
                    .contains(new WorkItemStatusChanged(
                            order.id(),
                            pending.id(),
                            WorkItemStatus.PROPOSED,
                            WorkItemStatus.CANCELLED,
                            FRONT_DESK,
                            NOW)));
            assertEquals(order.snapshot(), RepairOrder.restore(order.snapshot()).snapshot());
        }
    }

    @Nested
    class DueDate {

        @Test
        void aMoveFromADateSomeoneChangedMeanwhileIsRejected() {
            RepairOrder order = TestOrders.inProgress();
            order.changeDueDate(DUE, DUE.plusDays(2), TODAY, FRONT_DESK, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeDueDate(DUE, DUE.plusDays(1), TODAY, MECHANIC, NOW.plusSeconds(1)));

            assertEquals("order.dueDate.changed", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void aMoveIsNotHeldUpByAStatusChange() {
            // The date was seen at intake; the diagnosis started since then and left the date alone.
            RepairOrder order = TestOrders.inDiagnosis();

            order.changeDueDate(DUE, DUE.plusDays(1), TODAY, FRONT_DESK, NOW);

            assertEquals(DUE.plusDays(1), order.dueDate());
        }

        @Test
        void movingTheDueDateLogsTheMoveAndRaisesAnEvent() {
            RepairOrder order = TestOrders.inProgress();
            List<StatusChange<OrderStatus>> history = order.history();
            order.pullEvents();
            LocalDate later = DUE.plusDays(3);

            order.changeDueDate(order.dueDate(), later, TODAY.plusDays(1), FRONT_DESK, NOW);

            assertEquals(later, order.dueDate());
            assertEquals(history, order.history());
            assertEquals(List.of(new DueDateMoved(DUE, later, FRONT_DESK, NOW)), order.activities());
            assertEquals(List.of(new DueDateChanged(order.id(), DUE, later, FRONT_DESK, NOW)), order.pullEvents());
        }

        @Test
        void theSameDateChangesNothing() {
            RepairOrder order = TestOrders.accepted();
            order.pullEvents();

            order.changeDueDate(order.dueDate(), DUE, TODAY, FRONT_DESK, NOW);

            assertEquals(DUE, order.dueDate());
            assertEquals(List.of(), order.activities());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void aReadyOrderMayStillBeRescheduled() {
            RepairOrder order = TestOrders.ready();

            order.changeDueDate(order.dueDate(), TODAY, TODAY, FRONT_DESK, NOW);

            assertEquals(TODAY, order.dueDate());
        }

        @Test
        void notIntoThePastAndNotMissing() {
            RepairOrder order = TestOrders.accepted();

            var past = assertThrows(
                    DomainException.class,
                    () -> order.changeDueDate(order.dueDate(), TODAY, TODAY.plusDays(1), FRONT_DESK, NOW));
            var missing = assertThrows(
                    DomainException.class, () -> order.changeDueDate(order.dueDate(), null, TODAY, FRONT_DESK, NOW));

            assertEquals("order.dueDate.past", past.messageKey());
            assertEquals("order.dueDate.missing", missing.messageKey());
            assertEquals(DUE, order.dueDate());
        }

        @Test
        void lockedOnceTheOrderIsClosed() {
            RepairOrder handedOver = TestOrders.ready();
            handedOver.handOver(handedOver.version(), null, "Pays on Friday", FRONT_DESK, NOW);
            RepairOrder cancelled = TestOrders.accepted();
            cancelled.cancel(cancelled.version(), "Customer took the bike back", FRONT_DESK, NOW);

            for (RepairOrder order : List.of(handedOver, cancelled)) {
                var error = assertThrows(
                        DomainException.class,
                        () -> order.changeDueDate(order.dueDate(), DUE.plusDays(1), TODAY, FRONT_DESK, NOW));
                assertEquals("order.dueDate.locked", error.messageKey());
                assertEquals(DUE, order.dueDate());
            }
        }

        @Test
        void anOpenOrderIsOverdueFromTheDayAfterItsDueDate() {
            RepairOrder order = TestOrders.inProgress();

            assertFalse(order.isOverdue(DUE));
            assertTrue(order.isOverdue(DUE.plusDays(1)));
            assertTrue(TestOrders.accepted().isOverdue(DUE.plusDays(1)));
        }

        @Test
        void finishedWorkIsNeverOverdue() {
            RepairOrder ready = TestOrders.ready();
            RepairOrder handedOver = TestOrders.ready();
            handedOver.handOver(handedOver.version(), null, "Pays on Friday", FRONT_DESK, NOW);
            RepairOrder cancelled = TestOrders.accepted();
            cancelled.cancel(cancelled.version(), "Customer took the bike back", FRONT_DESK, NOW);

            LocalDate muchLater = DUE.plusDays(30);
            assertFalse(ready.isOverdue(muchLater));
            assertFalse(handedOver.isOverdue(muchLater));
            assertFalse(cancelled.isOverdue(muchLater));
        }
    }

    @Nested
    class HandOver {

        @Test
        void readyOrderIsHandedOver() {
            RepairOrder order = TestOrders.ready();

            order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW);

            assertEquals(OrderStatus.HANDED_OVER, order.status());
            assertEquals(Set.of(), order.availableActions());
            assertNull(order.history().getFirst().from());
        }

        @Test
        void orderInWorkCannotBeHandedOver() {
            RepairOrder order = TestOrders.inProgress();

            assertThrows(
                    IllegalTransitionException.class,
                    () -> order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW));
            assertFalse(order.availableActions().contains(OrderAction.HAND_OVER));
        }
    }

    @Nested
    class TakingBack {

        @Test
        void aReopenedItemPutsAReadyOrderBackInProgressUntilItIsDoneAgain() {
            RepairOrder order = TestOrders.ready();
            WorkItem brakes = order.items().getFirst();
            Money charged = order.balance().charged();
            order.pullEvents();
            assertEquals(Set.of(WorkItemAction.REOPEN), order.availableActions(brakes.id()));

            order.reopenWorkItem(brakes.id(), order.version(), "Still squeaks", MECHANIC, NOW);

            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            assertEquals(WorkItemStatus.IN_PROGRESS, brakes.status());
            assertEquals("Still squeaks", brakes.history().getLast().note());
            assertEquals(charged, order.balance().charged());
            assertEquals(
                    List.of(
                            new WorkItemStatusChanged(
                                    order.id(),
                                    brakes.id(),
                                    WorkItemStatus.DONE,
                                    WorkItemStatus.IN_PROGRESS,
                                    MECHANIC,
                                    NOW),
                            new OrderStatusChanged(
                                    order.id(), OrderStatus.READY, OrderStatus.IN_PROGRESS, MECHANIC, NOW)),
                    order.pullEvents());

            move(order, brakes, WorkItemAction.FINISH);
            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void reopeningAnItemEndsTheWaitForPartsOfTheOthers() {
            RepairOrder order = TestOrders.inProgress();
            WorkItem brakes = order.items().getFirst();
            move(order, brakes, WorkItemAction.START, WorkItemAction.FINISH);
            move(order, order.items().getLast(), WorkItemAction.WAIT_FOR_PARTS);
            assertEquals(OrderStatus.WAITING_FOR_PARTS, order.status());

            order.reopenWorkItem(brakes.id(), order.version(), "Finished by mistake", MECHANIC, NOW);

            assertEquals(OrderStatus.IN_PROGRESS, order.status());
        }

        @Test
        void anItemIsNotReopenedWithoutAReasonUnfinishedOrAfterTheHandover() {
            RepairOrder order = TestOrders.ready();
            WorkItem brakes = order.items().getFirst();

            assertRefused(
                    "order.reopen.reason",
                    () -> order.reopenWorkItem(brakes.id(), order.version(), " ", MECHANIC, NOW));
            assertRefused("order.reopen.reason", () -> move(order, brakes, WorkItemAction.REOPEN));
            assertEquals(OrderStatus.READY, order.status());

            assertRefused(
                    "order.stale",
                    () -> order.reopenWorkItem(brakes.id(), order.version() + 1, "Squeaks", MECHANIC, NOW));

            order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW);
            assertRefused(
                    "order.items.locked",
                    () -> order.reopenWorkItem(brakes.id(), order.version(), "Squeaks", MECHANIC, NOW));
            assertEquals(Set.of(), order.availableActions(brakes.id()));

            RepairOrder working = TestOrders.inProgress();
            assertRefused(
                    "order.workItem.stale",
                    () -> working.reopenWorkItem(
                            working.items().getFirst().id(), working.version(), "Squeaks", MECHANIC, NOW));
        }

        @Test
        void anEstimateBackInDiagnosisIsCorrectedAndSubmittedAgain() {
            RepairOrder order = TestOrders.awaitingApproval();
            WorkItem wrong = order.items().getLast();

            order.returnToDiagnosis(order.version(), "Wrong price", FRONT_DESK, NOW);

            assertEquals(OrderStatus.DIAGNOSIS, order.status());
            assertEquals("Wrong price", order.history().getLast().note());
            assertEquals(WorkItemStatus.CREATED, wrong.status());

            move(order, wrong, WorkItemAction.CANCEL);
            order.addWorkItem(8L, new Money(700), List.of(), MECHANIC, NOW);
            order.submitEstimate(ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW);

            assertEquals(new Money(3_000), order.approval().orElseThrow().total());
        }

        @Test
        void anOrderClosedWithoutRepairGoesBackToDiagnosisWithItsCancelledItems() {
            RepairOrder order = TestOrders.awaitingApproval();
            order.declineEstimate(order.version(), "Too expensive", FRONT_DESK, NOW);

            order.returnToDiagnosis(order.version(), "Agreed after all", FRONT_DESK, NOW);

            assertEquals(OrderStatus.DIAGNOSIS, order.status());
            assertEquals(Money.ZERO, order.estimateTotal());
            assertEquals(Set.of(OrderAction.CLOSE_WITHOUT_REPAIR, OrderAction.CANCEL), order.availableActions());
        }

        @Test
        void aRepairedOrderDoesNotGoBackToDiagnosis() {
            RepairOrder order = TestOrders.ready();

            assertEquals(Set.of(OrderAction.HAND_OVER), order.availableActions());
            assertThrows(
                    GuardViolationException.class,
                    () -> order.returnToDiagnosis(order.version(), "Wrong price", FRONT_DESK, NOW));
            assertEquals(OrderStatus.READY, order.status());
        }

        @Test
        void goingBackToDiagnosisNeedsAReasonAndTheOrderAsSeen() {
            RepairOrder order = TestOrders.awaitingApproval();

            assertRefused("order.return.reason", () -> order.returnToDiagnosis(order.version(), " ", FRONT_DESK, NOW));
            assertRefused(
                    "order.stale", () -> order.returnToDiagnosis(order.version() + 1, "Wrong price", FRONT_DESK, NOW));
            assertEquals(OrderStatus.APPROVAL, order.status());
        }

        private static void assertRefused(String messageKey, Executable change) {
            assertEquals(messageKey, assertThrows(DomainException.class, change).messageKey());
        }
    }
}
