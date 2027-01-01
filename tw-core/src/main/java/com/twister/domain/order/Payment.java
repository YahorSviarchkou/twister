package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * One entry of the money taken for an order. Twister is no cash register: a fiscal receipt comes from certified
 * equipment, and only its number may be noted here.
 *
 * @param amount more than zero for either kind (tw-docs/adr/0012)
 * @param receiptNumber the number of the external fiscal receipt, {@code null} if none was noted
 * @param note why, required for a correction; {@code null} if none was given
 */
public record Payment(
        PaymentKind kind,
        Money amount,
        PaymentMethod method,
        String receiptNumber,
        String note,
        UserId recordedBy,
        Instant at) {

    public static final int MAX_RECEIPT_NUMBER = 50;
    public static final int MAX_NOTE = 500;

    public Payment {
        Objects.requireNonNull(kind, "kind");
        if (amount == null || amount.equals(Money.ZERO)) {
            throw new DomainException("payment.amount.missing");
        }
        if (method == null) {
            throw new DomainException("payment.method.missing");
        }
        receiptNumber = textOrNull(receiptNumber);
        if (receiptNumber != null && receiptNumber.length() > MAX_RECEIPT_NUMBER) {
            throw new DomainException("payment.receiptNumber.tooLong", MAX_RECEIPT_NUMBER);
        }
        note = textOrNull(note);
        if (note == null && kind == PaymentKind.CORRECTION) {
            throw new DomainException("payment.note.missing");
        }
        if (note != null && note.length() > MAX_NOTE) {
            throw new DomainException("payment.note.tooLong", MAX_NOTE);
        }
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(at, "at");
    }

    private static String textOrNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
