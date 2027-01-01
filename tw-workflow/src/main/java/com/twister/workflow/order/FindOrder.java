package com.twister.workflow.order;

/**
 * Finds the order a receipt or a tag names.
 *
 * @param number the whole number as printed or scanned, for example {@code 2026-0142}
 */
public record FindOrder(String number) {}
