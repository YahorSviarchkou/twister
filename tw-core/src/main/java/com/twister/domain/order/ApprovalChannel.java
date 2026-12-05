package com.twister.domain.order;

/** How the customer approved the estimate. {@link #AUTOMATIC} is set only by {@link ApprovalPolicy}. */
public enum ApprovalChannel {
    IN_PERSON,
    PHONE,
    MESSENGER,
    AUTOMATIC
}
