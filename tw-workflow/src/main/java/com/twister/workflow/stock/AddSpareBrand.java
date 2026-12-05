package com.twister.workflow.stock;

/**
 * The owner adds a spare brand while filling in a spare.
 *
 * @param name required and unique, ignoring case
 */
public record AddSpareBrand(String name) {}
