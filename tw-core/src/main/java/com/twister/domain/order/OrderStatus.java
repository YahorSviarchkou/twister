package com.twister.domain.order;

/** See tw-docs/diagrams/state-order.mmd. */
public enum OrderStatus {
    ACCEPTED,
    DIAGNOSIS,
    APPROVAL,
    IN_PROGRESS,
    WAITING_FOR_PARTS,
    READY,
    HANDED_OVER,
    CANCELLED
}
