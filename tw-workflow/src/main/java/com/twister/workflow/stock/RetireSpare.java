package com.twister.workflow.stock;

/**
 * The owner stops offering a spare, or offers it again. Past orders keep it, and so does everything it stores.
 *
 * @param retired {@code false} to offer the spare again
 */
public record RetireSpare(long id, boolean retired) {}
