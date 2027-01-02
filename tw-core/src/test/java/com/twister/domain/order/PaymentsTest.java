package com.twister.domain.order;

import static com.twister.domain.order.TestOrders.FRONT_DESK;
import static com.twister.domain.order.TestOrders.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PaymentsTest {

    private static Payment paid(long minor) {
        return new Payment(PaymentKind.PAYMENT, new Money(minor), PaymentMethod.CASH, null, null, FRONT_DESK, NOW);
    }

    private static Payment takenBack(long minor) {
        return new Payment(
                PaymentKind.CORRECTION, new Money(minor), PaymentMethod.CASH, null, "Typed twice", FRONT_DESK, NOW);
    }

    private static void refused(String key, Executable action) {
        assertEquals(key, assertThrows(DomainException.class, action).messageKey());
    }

    @Test
    void theBalanceCountsTheWorkAndTheDiagnosisFee() {
        RepairOrder order = TestOrders.ready();
        Money charged = order.estimateTotal().plus(new Money(500));

        assertEquals(new Balance(charged, Money.ZERO), order.balance());
        assertEquals(charged, order.balance().due());
        assertTrue(order.balance().isOwed());
    }

    @Test
    void severalPaymentsReduceWhatIsDue() {
        RepairOrder order = TestOrders.ready();
        long charged = order.balance().charged().minor();

        order.recordPayment(order.version(), paid(300));
        order.recordPayment(order.version(), paid(200));

        assertEquals(new Money(charged - 500), order.balance().due());
        assertEquals(List.of(paid(300), paid(200)), order.payments());
    }

    @Test
    void aDepositBeforeTheEstimateIsOverpaidForNow() {
        RepairOrder order = TestOrders.accepted();
        order.pullEvents();

        order.recordPayment(order.version(), paid(1_000));

        assertEquals(Money.ZERO, order.balance().due());
        assertEquals(new Money(1_000), order.balance().overpaid());
        assertFalse(order.balance().isOwed());
        assertEquals(List.of(new PaymentRecorded(order.id(), paid(1_000), NOW)), order.pullEvents());
    }

    @Test
    void aCorrectionIsAnEntryOfItsOwn() {
        RepairOrder order = TestOrders.accepted();
        order.recordPayment(order.version(), paid(1_000));

        order.recordPayment(order.version(), takenBack(400));

        assertEquals(new Money(600), order.balance().paid());
        assertEquals(2, order.payments().size());
    }

    @Test
    void noMoreIsTakenBackThanWasPaid() {
        RepairOrder order = TestOrders.accepted();
        order.recordPayment(order.version(), paid(300));

        refused("payment.correction.tooMuch", () -> order.recordPayment(order.version(), takenBack(301)));
        assertEquals(1, order.payments().size());
    }

    @Test
    void aPaymentNeedsTheOrderTheUserSaw() {
        RepairOrder order = TestOrders.accepted();

        refused("order.stale", () -> order.recordPayment(order.version() + 1, paid(300)));
        assertEquals(List.of(), order.payments());
    }

    @Test
    void aDebtIsPaidAfterTheHandover() {
        RepairOrder order = TestOrders.ready();
        order.handOver(order.version(), null, "Pays on Friday", FRONT_DESK, NOW);

        order.recordPayment(order.version(), paid(order.balance().due().minor()));

        assertFalse(order.balance().isOwed());
    }

    @Test
    void aDepositIsReturnedAfterACancellation() {
        RepairOrder order = TestOrders.accepted();
        order.recordPayment(order.version(), paid(1_000));
        order.cancel(order.version(), "Customer took the bike back", FRONT_DESK, NOW);

        order.recordPayment(order.version(), takenBack(1_000));

        assertEquals(new Balance(Money.ZERO, Money.ZERO), order.balance());
    }

    @Test
    void theHandoverTakesNoCorrection() {
        RepairOrder order = TestOrders.ready();
        order.recordPayment(order.version(), paid(1_000));

        assertThrows(
                IllegalArgumentException.class,
                () -> order.handOver(order.version(), takenBack(400), "Pays on Friday", FRONT_DESK, NOW));
        assertEquals(new Money(1_000), order.balance().paid());
        assertEquals(OrderStatus.READY, order.status());
    }

    @Test
    void aNewChargeIsAnnouncedSoThatNoScreenQuotesTheOldBalance() {
        RepairOrder order = TestOrders.accepted();
        order.startDiagnosis(FRONT_DESK, NOW);
        order.pullEvents();

        order.recordDiagnosis(0, "Worn pads", new Money(500), FRONT_DESK, NOW);
        assertEquals(List.of(new ChargesChanged(order.id(), NOW)), order.pullEvents());

        order.addWorkItem(7, new Money(2_000), List.of(), FRONT_DESK, NOW);
        assertEquals(List.of(new ChargesChanged(order.id(), NOW)), order.pullEvents());
    }

    @Test
    void aPaidOrderIsHandedOverWithoutAReason() {
        RepairOrder order = TestOrders.ready();
        Payment rest = paid(order.balance().due().minor());

        order.handOver(order.version(), rest, "  ", FRONT_DESK, NOW);

        assertEquals(OrderStatus.HANDED_OVER, order.status());
        assertEquals(List.of(rest), order.payments());
        assertNull(order.history().getLast().note());
    }

    @Test
    void aDebtAtTheHandoverNeedsAReasonWhichTheHistoryKeeps() {
        RepairOrder order = TestOrders.ready();

        refused("order.handOver.debtReason", () -> order.handOver(order.version(), paid(1), " ", FRONT_DESK, NOW));
        assertEquals(OrderStatus.READY, order.status());
        assertEquals(List.of(), order.payments());

        order.handOver(order.version(), paid(1), " Pays on Friday ", FRONT_DESK, NOW);

        assertEquals("Pays on Friday", order.history().getLast().note());
        assertTrue(order.balance().isOwed());
    }

    @Test
    void aReasonIsNotKeptWhenNothingIsOwed() {
        RepairOrder order = TestOrders.ready();

        order.handOver(order.version(), paid(order.balance().due().minor()), "Pays on Friday", FRONT_DESK, NOW);

        assertNull(order.history().getLast().note());
    }

    @Test
    void theHandoverNeedsTheBalanceTheUserSaw() {
        RepairOrder order = TestOrders.ready();

        refused("order.stale", () -> order.handOver(order.version() + 1, null, "Pays later", FRONT_DESK, NOW));
        assertEquals(OrderStatus.READY, order.status());
    }

    @Test
    void storedPaymentsSurviveARestore() {
        RepairOrder order = TestOrders.ready();
        order.recordPayment(order.version(), paid(700));
        order.recordPayment(order.version(), takenBack(200));

        assertEquals(order.balance(), RepairOrder.restore(order.snapshot()).balance());
        assertEquals(order.payments(), RepairOrder.restore(order.snapshot()).payments());
    }

    @Test
    void anEntrySaysHowMuchAndHow() {
        refused("payment.amount.missing", () -> paid(0));
        refused(
                "payment.amount.missing",
                () -> new Payment(PaymentKind.PAYMENT, null, PaymentMethod.CARD, null, null, FRONT_DESK, NOW));
        refused(
                "payment.method.missing",
                () -> new Payment(PaymentKind.PAYMENT, new Money(1), null, null, null, FRONT_DESK, NOW));
    }

    @Test
    void aCorrectionSaysWhy() {
        refused(
                "payment.note.missing",
                () -> new Payment(
                        PaymentKind.CORRECTION, new Money(1), PaymentMethod.CASH, null, " ", FRONT_DESK, NOW));
    }

    @ParameterizedTest
    @EnumSource(PaymentMethod.class)
    void theReceiptNumberIsOptionalAndStripped(PaymentMethod method) {
        assertNull(new Payment(PaymentKind.PAYMENT, new Money(1), method, " ", null, FRONT_DESK, NOW).receiptNumber());
        assertEquals(
                "0042",
                new Payment(PaymentKind.PAYMENT, new Money(1), method, " 0042 ", null, FRONT_DESK, NOW)
                        .receiptNumber());
        refused(
                "payment.receiptNumber.tooLong",
                () -> new Payment(
                        PaymentKind.PAYMENT,
                        new Money(1),
                        method,
                        "1".repeat(Payment.MAX_RECEIPT_NUMBER + 1),
                        null,
                        FRONT_DESK,
                        NOW));
    }
}
