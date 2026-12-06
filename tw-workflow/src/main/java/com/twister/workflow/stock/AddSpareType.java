package com.twister.workflow.stock;

/**
 * The owner adds a spare type, such as chains or brake pads, while filling in a spare.
 *
 * @param name required and unique, ignoring case
 */
public record AddSpareType(String name) {}
