package com.twister.workflow.stock;

/**
 * A finished work item used more of a spare than the stock had.
 *
 * @param inStock what the stock had before, all of it written off
 */
public record PartShortage(String spareName, int used, int inStock) {}
