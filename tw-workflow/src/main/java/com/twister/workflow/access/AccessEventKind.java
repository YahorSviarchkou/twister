package com.twister.workflow.access;

public enum AccessEventKind {
    RECOVERED_WITH_CODE,
    RECOVERY_CODE_ISSUED,
    OWNER_PIN_RESET,
    SIGN_IN_MODE_CHANGED,
    USER_CREATED,
    USER_ROLES_CHANGED,
    USER_DEACTIVATED,
    USER_REACTIVATED,
    /** The PIN of somebody who is not an owner; see {@link #OWNER_PIN_RESET}. */
    USER_PIN_RESET
}
