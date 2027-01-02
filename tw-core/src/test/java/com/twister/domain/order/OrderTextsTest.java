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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** The limits of the texts typed into an order, and that an order stored with longer ones still works. */
class OrderTextsTest {

    private static final String PAGE = "ж".repeat(5_000);
    private static final String LONGEST_REASON = "ж".repeat(OrderTexts.REASON_MAX);

    @Test
    void theComplaintIsLimitedInCharactersAndLines() {
        String longest = "ж".repeat(OrderTexts.COMPLAINT_MAX);
        String lines = "x\n".repeat(OrderTexts.COMPLAINT_LINES_MAX);

        assertEquals(longest, accept(" " + longest + "\n").complaint());
        assertEquals(lines.strip(), accept(lines).complaint());
        assertRefused("order.complaint.tooLong", () -> accept(longest + "ж"));
        assertRefused("order.complaint.tooLong", () -> accept(lines + "x"));
    }

    @Test
    void theFindingsAreLimited() {
        RepairOrder order = TestOrders.inDiagnosis();

        assertRefused("order.diagnosis.tooLong", () -> order.recordDiagnosis(0, PAGE, Money.ZERO, MECHANIC, NOW));
        assertRefused(
                "order.diagnosis.tooLong",
                () -> order.recordDiagnosis(0, "\n".repeat(5_000) + "Loose chain", Money.ZERO, MECHANIC, NOW));
        order.recordDiagnosis(0, "ж".repeat(OrderTexts.FINDINGS_MAX), Money.ZERO, MECHANIC, NOW);

        assertEquals(
                OrderTexts.FINDINGS_MAX,
                order.diagnosis().orElseThrow().findings().length());
    }

    @Test
    void everyReasonIsLimitedAndARefusalChangesNothing() {
        RepairOrder inApproval = TestOrders.awaitingApproval();
        RepairOrder ready = TestOrders.ready();
        var before = inApproval.snapshot();
        var readyBefore = ready.snapshot();
        var item = ready.items().getFirst().id();

        assertRefused("order.reason.tooLong", () -> inApproval.cancel(inApproval.version(), PAGE, FRONT_DESK, NOW));
        assertRefused(
                "order.reason.tooLong", () -> inApproval.declineEstimate(inApproval.version(), PAGE, FRONT_DESK, NOW));
        assertRefused(
                "order.reason.tooLong",
                () -> inApproval.returnToDiagnosis(inApproval.version(), PAGE, FRONT_DESK, NOW));
        assertRefused("order.reason.tooLong", () -> ready.reopenWorkItem(item, ready.version(), PAGE, FRONT_DESK, NOW));
        assertRefused("order.reason.tooLong", () -> ready.handOver(ready.version(), null, PAGE, FRONT_DESK, NOW));
        assertEquals(before, inApproval.snapshot());
        assertEquals(readyBefore, ready.snapshot());

        ready.handOver(ready.version(), null, LONGEST_REASON, FRONT_DESK, NOW);
        assertEquals(LONGEST_REASON, ready.history().getLast().note());
    }

    @Test
    void theNameOfWhoApprovedIsLimited() {
        RepairOrder order = TestOrders.awaitingApproval();

        assertRefused(
                "order.approval.approvedBy.tooLong",
                () -> order.approveEstimate(order.version(), ApprovalChannel.PHONE, PAGE, FRONT_DESK, NOW));
        assertEquals(OrderStatus.APPROVAL, order.status());
    }

    @Test
    void anOrderStoredWithLongerTextsOpensAndGetsAnotherFee() {
        RepairOrder.Snapshot s = TestOrders.diagnosed().snapshot();
        RepairOrder stored = RepairOrder.restore(new RepairOrder.Snapshot(
                s.id(),
                s.number(),
                s.customerId(),
                s.subjectId(),
                PAGE,
                s.intake(),
                s.dueDate(),
                new DiagnosticReport(PAGE, s.diagnosis().fee(), MECHANIC, NOW),
                s.approval(),
                s.items(),
                s.history(),
                s.activities(),
                s.payments(),
                s.version()));

        stored.recordDiagnosis(1, PAGE, new Money(900), MECHANIC, NOW);

        assertEquals(PAGE, stored.complaint());
        assertEquals(new Money(900), stored.diagnosis().orElseThrow().fee());
    }

    private static RepairOrder accept(String complaint) {
        RepairOrder usual = TestOrders.accepted();
        return RepairOrder.accept(
                usual.number(),
                usual.customerId(),
                usual.subjectId(),
                complaint,
                IntakeNotes.NONE,
                DUE,
                TODAY,
                FRONT_DESK,
                NOW);
    }

    private static void assertRefused(String key, Executable action) {
        assertEquals(key, assertThrows(DomainException.class, action).messageKey());
    }
}
