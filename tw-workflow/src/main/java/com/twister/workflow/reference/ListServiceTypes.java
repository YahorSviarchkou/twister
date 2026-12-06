package com.twister.workflow.reference;

/**
 * Anyone at the desk looks up a service and its price.
 *
 * @param query words that each occur in the name or description, ignoring case; blank lists the whole price list
 */
public record ListServiceTypes(String query) {}
