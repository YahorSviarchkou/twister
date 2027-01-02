package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Orders brought to each stage through the public API, so fixtures cannot skip a rule. */
final class TestOrders {

    static final UserId FRONT_DESK = new UserId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    static final UserId MECHANIC = new UserId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    /** The workshop's calendar day at {@link #NOW}. */
    static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    static final LocalDate DUE = TODAY.plusDays(4);
    static final ApprovalPolicy THRESHOLD_1000 = new ApprovalPolicy(new Money(1_000));

    private TestOrders() {}

    static RepairOrder accepted() {
        return accepted(DUE, NOW, TODAY);
    }

    static RepairOrder accepted(LocalDate dueDate, Instant at, LocalDate today) {
        return RepairOrder.accept(
                new OrderNumber(2026, 1),
                new CustomerId(UUID.randomUUID()),
                new SubjectId(UUID.randomUUID()),
                "Rear brake squeaks",
                IntakeNotes.NONE,
                dueDate,
                today,
                FRONT_DESK,
                at);
    }

    static RepairOrder inDiagnosis() {
        RepairOrder order = accepted();
        order.startDiagnosis(MECHANIC, NOW);
        return order;
    }

    static RepairOrder diagnosed() {
        RepairOrder order = inDiagnosis();
        order.recordDiagnosis(0, "Worn brake pads", new Money(500), MECHANIC, NOW);
        return order;
    }

    /** Labour 1500 and two parts of 400: total 2300. */
    static WorkItem addBrakeJob(RepairOrder order) {
        return order.addWorkItem(7L, new Money(1_500), List.of(new PartLine(42L, 2, new Money(400))), MECHANIC, NOW);
    }

    /** Labour 600, no parts. */
    static WorkItem addTuneUp(RepairOrder order) {
        return order.addWorkItem(8L, new Money(600), List.of(), MECHANIC, NOW);
    }

    static RepairOrder awaitingApproval() {
        RepairOrder order = diagnosed();
        addBrakeJob(order);
        addTuneUp(order);
        order.submitEstimate(ApprovalPolicy.ALWAYS_ASK, FRONT_DESK, NOW);
        return order;
    }

    static RepairOrder inProgress() {
        RepairOrder order = awaitingApproval();
        order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Ivan Petrov", FRONT_DESK, NOW);
        return order;
    }

    static RepairOrder ready() {
        RepairOrder order = inProgress();
        for (WorkItem item : order.items()) {
            order.changeWorkItem(item.id(), item.status(), WorkItemAction.START, order.version(), MECHANIC, NOW);
            order.changeWorkItem(item.id(), item.status(), WorkItemAction.FINISH, order.version(), MECHANIC, NOW);
        }
        return order;
    }
}
