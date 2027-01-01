package com.twister.domain.order;

/** Which way an entry counts. Entries are never changed or deleted, so a mistake is taken back by one of its own. */
public enum PaymentKind {
    /** Money from the customer: a deposit, a part or the rest. */
    PAYMENT,
    /** Money returned to the customer, or an entry made by mistake; takes the amount off what was paid. */
    CORRECTION
}
