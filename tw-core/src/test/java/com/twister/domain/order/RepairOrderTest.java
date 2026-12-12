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

class RepairOrderTest {

    private static List<OrderStatus> statuses(RepairOrder order) {
        return order.history().stream().map(StatusChange::to).toList();
    }

    private static void move(RepairOrder order, WorkItem item, WorkItemAction... actions) {
        for (WorkItemAction action : actions) {
            order.changeWorkItem(item.id(), item.status(), action, MECHANIC, NOW);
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

            order.recordDiagnosis("Worn pads and a bent rotor", new Money(700), MECHANIC, NOW);

            DiagnosticReport report = order.diagnosis().orElseThrow();
            assertEquals("Worn pads and a bent rotor", report.findings());
            assertEquals(new Money(700), report.fee());
            assertEquals(MECHANIC, report.diagnosedBy());
        }

        @Test
        void diagnosisIsLockedAtIntakeAndItemsAreLockedAfterRepair() {
            RepairOrder accepted = TestOrders.accepted();
            RepairOrder ready = TestOrders.ready();

            var diagnosis =
                    assertThrows(DomainException.class, () -> accepted.recordDiagnosis("x", Money.ZERO, MECHANIC, NOW));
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
            order.handOver(FRONT_DESK, NOW);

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

            order.approveEstimate(ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW);

            Approval approval = order.approval().orElseThrow();
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
            assertEquals("Ivan Petrov", approval.approvedBy());
            assertEquals(new Money(2_900), approval.total());
            assertEquals(FRONT_DESK, approval.recordedBy());
        }

        @Test
        void staffCannotRecordAnAutomaticApproval() {
            RepairOrder order = TestOrders.awaitingApproval();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.approveEstimate(ApprovalChannel.AUTOMATIC, null, FRONT_DESK, NOW));

            assertEquals("order.approval.channel", error.messageKey());
        }

        @Test
        void rejectedApprovalLeavesTheOrderUntouched() {
            RepairOrder order = TestOrders.diagnosed();
            addTuneUp(order);
            order.pullEvents();

            assertThrows(
                    IllegalTransitionException.class,
                    () -> order.approveEstimate(ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW));

            assertTrue(order.approval().isEmpty());
            assertEquals(OrderStatus.DIAGNOSIS, order.status());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void customerApprovesPartOfTheEstimate() {
            RepairOrder order = TestOrders.awaitingApproval();
            WorkItem tuneUp = order.items().getLast();

            move(order, tuneUp, WorkItemAction.CANCEL);
            order.approveEstimate(ApprovalChannel.IN_PERSON, "Ivan Petrov", FRONT_DESK, NOW);

            assertEquals(new Money(2_300), order.approval().orElseThrow().total());
            assertEquals(OrderStatus.IN_PROGRESS, order.status());
        }

        @Test
        void approvalNeedsSomethingToApprove() {
            RepairOrder order = TestOrders.awaitingApproval();
            order.items().forEach(item -> move(order, item, WorkItemAction.CANCEL));

            var error = assertThrows(
                    GuardViolationException.class,
                    () -> order.approveEstimate(ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW));

            assertEquals("order.estimate.empty", error.reason());
            assertEquals(Set.of(OrderAction.CANCEL), order.availableActions());
        }

        @Test
        void customerDeclinesTheEstimate() {
            RepairOrder order = TestOrders.awaitingApproval();

            order.cancel(order.status(), "Customer declined the estimate", FRONT_DESK, NOW);

            assertEquals(OrderStatus.CANCELLED, order.status());
            assertEquals(
                    "Customer declined the estimate", order.history().getLast().note());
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
            assertEquals(Set.of(), order.availableActions(brakes.id()));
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
            WorkItem extra = order.proposeExtraWork(
                    OrderStatus.IN_PROGRESS, 8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            order.approveExtraWork(extra.id(), ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeWorkItem(
                            extra.id(), WorkItemStatus.PROPOSED, WorkItemAction.CANCEL, MECHANIC, NOW));

            assertEquals("order.workItem.stale", error.messageKey());
            assertEquals(WorkItemStatus.CREATED, extra.status());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void unknownItemIsRejected() {
            RepairOrder order = TestOrders.inProgress();
            WorkItemId unknown = WorkItemId.newId();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeWorkItem(unknown, WorkItemStatus.CREATED, WorkItemAction.START, MECHANIC, NOW));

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

            order.cancel(order.status(), "Customer took the bike back", FRONT_DESK, NOW);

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
            RepairOrder order = TestOrders.awaitingApproval();
            order.approveEstimate(ApprovalChannel.PHONE, "Customer", FRONT_DESK, NOW);
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.cancel(OrderStatus.APPROVAL, "Customer declined the estimate", FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void needsAReason() {
            RepairOrder order = TestOrders.accepted();

            var missing =
                    assertThrows(DomainException.class, () -> order.cancel(order.status(), null, FRONT_DESK, NOW));
            var blank = assertThrows(DomainException.class, () -> order.cancel(order.status(), " ", FRONT_DESK, NOW));

            assertEquals("order.cancel.reason", missing.messageKey());
            assertEquals("order.cancel.reason", blank.messageKey());
        }

        @Test
        void readyOrderCannotBeCancelled() {
            RepairOrder order = TestOrders.ready();

            assertThrows(
                    IllegalTransitionException.class,
                    () -> order.cancel(order.status(), "Changed mind", FRONT_DESK, NOW));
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
                        () -> order.proposeExtraWork(
                                order.status(), 8L, new Money(600), List.of(), THRESHOLD_1000, MECHANIC, NOW));

                assertEquals("order.extraWork.notInWork", error.messageKey());
                assertEquals(before, order.snapshot());
                assertEquals(List.of(), order.pullEvents());
            }
        }

        @Test
        void aProposalFromInProgressIsRejectedAfterTheOrderStartsWaitingForParts() {
            RepairOrder order = TestOrders.inProgress();
            order.items().forEach(item -> move(order, item, WorkItemAction.WAIT_FOR_PARTS));
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.proposeExtraWork(
                            OrderStatus.IN_PROGRESS,
                            8L,
                            new Money(600),
                            List.of(),
                            ApprovalPolicy.ALWAYS_ASK,
                            MECHANIC,
                            NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void pendingProposalBlocksTheFinishGuardAfterTheActiveWorkIsDone() {
            RepairOrder order = TestOrders.inProgress();
            List<WorkItem> original = order.items();
            WorkItem extra = order.proposeExtraWork(
                    order.status(), 8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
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
            WorkItem extra = order.proposeExtraWork(
                    order.status(), 8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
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
            WorkItem extra = order.proposeExtraWork(
                    order.status(), 8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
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
            WorkItem pending = order.proposeExtraWork(
                    order.status(), 8L, new Money(600), List.of(), ApprovalPolicy.ALWAYS_ASK, MECHANIC, NOW);
            WorkItem approved = order.proposeExtraWork(
                    order.status(), 8L, new Money(600), List.of(), THRESHOLD_1000, MECHANIC, NOW);
            order.pullEvents();

            order.cancel(order.status(), "Customer collected the vehicle", FRONT_DESK, NOW);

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
        void aDueDateChangeFromIntakeIsRejectedAfterDiagnosisStarts() {
            RepairOrder order = TestOrders.inDiagnosis();
            var before = order.snapshot();
            order.pullEvents();

            var error = assertThrows(
                    DomainException.class,
                    () -> order.changeDueDate(OrderStatus.ACCEPTED, DUE.plusDays(1), TODAY, FRONT_DESK, NOW));

            assertEquals("order.stale", error.messageKey());
            assertEquals(before, order.snapshot());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void movingTheDueDateLogsTheMoveAndRaisesAnEvent() {
            RepairOrder order = TestOrders.inProgress();
            List<StatusChange<OrderStatus>> history = order.history();
            order.pullEvents();
            LocalDate later = DUE.plusDays(3);

            order.changeDueDate(order.status(), later, TODAY.plusDays(1), FRONT_DESK, NOW);

            assertEquals(later, order.dueDate());
            assertEquals(history, order.history());
            assertEquals(List.of(new DueDateMoved(DUE, later, FRONT_DESK, NOW)), order.activities());
            assertEquals(List.of(new DueDateChanged(order.id(), DUE, later, FRONT_DESK, NOW)), order.pullEvents());
        }

        @Test
        void theSameDateChangesNothing() {
            RepairOrder order = TestOrders.accepted();
            order.pullEvents();

            order.changeDueDate(order.status(), DUE, TODAY, FRONT_DESK, NOW);

            assertEquals(DUE, order.dueDate());
            assertEquals(List.of(), order.activities());
            assertEquals(List.of(), order.pullEvents());
        }

        @Test
        void aReadyOrderMayStillBeRescheduled() {
            RepairOrder order = TestOrders.ready();

            order.changeDueDate(order.status(), TODAY, TODAY, FRONT_DESK, NOW);

            assertEquals(TODAY, order.dueDate());
        }

        @Test
        void notIntoThePastAndNotMissing() {
            RepairOrder order = TestOrders.accepted();

            var past = assertThrows(
                    DomainException.class,
                    () -> order.changeDueDate(order.status(), TODAY, TODAY.plusDays(1), FRONT_DESK, NOW));
            var missing = assertThrows(
                    DomainException.class, () -> order.changeDueDate(order.status(), null, TODAY, FRONT_DESK, NOW));

            assertEquals("order.dueDate.past", past.messageKey());
            assertEquals("order.dueDate.missing", missing.messageKey());
            assertEquals(DUE, order.dueDate());
        }

        @Test
        void lockedOnceTheOrderIsClosed() {
            RepairOrder handedOver = TestOrders.ready();
            handedOver.handOver(FRONT_DESK, NOW);
            RepairOrder cancelled = TestOrders.accepted();
            cancelled.cancel(OrderStatus.ACCEPTED, "Customer took the bike back", FRONT_DESK, NOW);

            for (RepairOrder order : List.of(handedOver, cancelled)) {
                var error = assertThrows(
                        DomainException.class,
                        () -> order.changeDueDate(order.status(), DUE.plusDays(1), TODAY, FRONT_DESK, NOW));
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
            handedOver.handOver(FRONT_DESK, NOW);
            RepairOrder cancelled = TestOrders.accepted();
            cancelled.cancel(OrderStatus.ACCEPTED, "Customer took the bike back", FRONT_DESK, NOW);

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

            order.handOver(FRONT_DESK, NOW);

            assertEquals(OrderStatus.HANDED_OVER, order.status());
            assertEquals(Set.of(), order.availableActions());
            assertNull(order.history().getFirst().from());
        }

        @Test
        void orderInWorkCannotBeHandedOver() {
            RepairOrder order = TestOrders.inProgress();

            assertThrows(IllegalTransitionException.class, () -> order.handOver(FRONT_DESK, NOW));
            assertFalse(order.availableActions().contains(OrderAction.HAND_OVER));
        }
    }
}
