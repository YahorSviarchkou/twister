package com.twister.domain.order;

/** Requests to change a work item's status; see {@link WorkItemTransitions}. */
public enum WorkItemAction {
    START,
    WAIT_FOR_PARTS,
    PARTS_ARRIVED,
    FINISH,
    REOPEN,
    CANCEL,
    APPROVE,
    DECLINE
}
