package com.twister.domain.access;

/** An action that only some roles may take; which ones is decided by the access policy (tw-docs/adr/0010). */
public enum Permission {
    /** See the order board and open an order card. Every role has it today; a role added later might not. */
    ORDER_VIEW,
    ORDER_ACCEPT,
    ORDER_DIAGNOSE,
    ORDER_APPROVE_ESTIMATE,
    /** Take an estimate, or an order closed without repair, back to the diagnosis. */
    ORDER_RETURN_TO_DIAGNOSIS,
    ORDER_CANCEL,
    /** Give the vehicle back, and record what the customer pays then. */
    ORDER_HAND_OVER,
    /** Record payments and their corrections. */
    ORDER_TAKE_PAYMENT,
    WORK_ITEM_CHANGE,
    /** Find customers with their vehicles. Every role has it today; a role added later might not. */
    CUSTOMER_VIEW,
    /** Register and change customers and register their vehicles. */
    CUSTOMER_MANAGE,
    /** See the service price list, the spares and their stock. Every role has it today. */
    REFERENCES_VIEW,
    /** Add and change services, spares and their types and brands. */
    REFERENCES_MANAGE,
    USERS_MANAGE,
    /** Change the workshop's details and print settings. Everybody signed in may read them. */
    WORKSHOP_MANAGE
}
