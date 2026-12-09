package com.twister.domain.order;

/** See tw-docs/diagrams/state-work-item.mmd. */
public enum WorkItemStatus {
    CREATED,
    WAITING_FOR_PARTS,
    IN_PROGRESS,
    DONE,
    CANCELLED,
    PROPOSED,
    DECLINED
}
