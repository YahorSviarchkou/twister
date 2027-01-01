package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import com.twister.domain.order.Payment;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.shared.Money;
import java.time.Instant;

/**
 * What the front desk enters about money that changed hands; who and when come from the use case.
 *
 * @param receiptNumber the number of the external fiscal receipt, blank or {@code null} if none
 * @param note why, required for a correction
 */
public record PaymentEntry(PaymentKind kind, Money amount, PaymentMethod method, String receiptNumber, String note) {

    Payment by(UserId user, Instant at) {
        return new Payment(kind, amount, method, receiptNumber, note, user, at);
    }
}
