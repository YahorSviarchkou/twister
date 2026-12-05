package com.twister.domain.access;

/** An action that only some roles may take; which ones is decided by the access policy (tw-docs/adr/0010). */
public enum Permission {
    ORDER_ACCEPT,
    ORDER_DIAGNOSE,
    ORDER_APPROVE_ESTIMATE,
    ORDER_CANCEL,
    ORDER_HAND_OVER,
    WORK_ITEM_CHANGE,
    USERS_MANAGE
}
