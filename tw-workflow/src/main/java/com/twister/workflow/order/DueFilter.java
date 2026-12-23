package com.twister.workflow.order;

/** Due dates of orders whose work is still open, relative to the workshop's calendar day. */
public enum DueFilter {
    OVERDUE,
    TODAY,
    TODAY_OR_OVERDUE
}
