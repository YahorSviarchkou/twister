package com.twister.domain.order;

import com.twister.domain.shared.Money;
import java.util.Objects;

/**
 * What an order costs against what was paid for it.
 *
 * @param charged the active work and the diagnosis fee
 * @param paid the payments without what was taken back
 */
public record Balance(Money charged, Money paid) {

    public Balance {
        Objects.requireNonNull(charged, "charged");
        Objects.requireNonNull(paid, "paid");
    }

    /** What the customer still owes, zero if nothing. */
    public Money due() {
        return beyond(charged, paid);
    }

    /** What was paid beyond the charge, for example a deposit before the estimate; zero if nothing. */
    public Money overpaid() {
        return beyond(paid, charged);
    }

    public boolean isOwed() {
        return paid.isLessThan(charged);
    }

    private static Money beyond(Money more, Money less) {
        return less.isLessThan(more) ? new Money(more.minor() - less.minor()) : Money.ZERO;
    }
}
