package com.twister.domain.order;

/** Requests to change an order's status; see {@link OrderTransitions}. */
public enum OrderAction {
    START_DIAGNOSIS(true),
    SUBMIT_ESTIMATE(true),
    CLOSE_WITHOUT_REPAIR(true),
    RETURN_TO_DIAGNOSIS(true),
    DECLINE_ESTIMATE(true),
    APPROVE_ESTIMATE(true),
    WAIT_FOR_PARTS(false),
    PARTS_ARRIVED(false),
    FINISH(false),
    REOPEN(false),
    HAND_OVER(true),
    CANCEL(true);

    private final boolean manual;

    OrderAction(boolean manual) {
        this.manual = manual;
    }

    /** Whether a user triggers the action; the others follow from the work items and are never offered in the UI. */
    public boolean isManual() {
        return manual;
    }
}
