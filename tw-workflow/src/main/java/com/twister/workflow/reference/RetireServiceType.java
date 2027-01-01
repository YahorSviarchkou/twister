package com.twister.workflow.reference;

/**
 * The owner stops offering a service, or offers it again. Past orders keep it, and so does everything it stores.
 *
 * @param retired {@code false} to offer the service again
 */
public record RetireServiceType(long id, boolean retired) {}
