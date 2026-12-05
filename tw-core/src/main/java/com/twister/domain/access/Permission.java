package com.twister.domain.access;

/** An action that only some roles may take; which ones is decided by the access policy (tw-docs/adr/0010). */
public enum Permission {
    ORDER_ACCEPT,
    ORDER_DIAGNOSE,
    ORDER_APPROVE_ESTIMATE,
    ORDER_CANCEL,
    ORDER_HAND_OVER,
    WORK_ITEM_CHANGE,
    /** Find customers with their vehicles. Every role has it today; a role added later might not. */
    CUSTOMER_VIEW,
    /** Register and change customers and register their vehicles. */
    CUSTOMER_MANAGE,
    USERS_MANAGE
}
