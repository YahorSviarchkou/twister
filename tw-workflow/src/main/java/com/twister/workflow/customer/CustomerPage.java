package com.twister.workflow.customer;

import java.util.List;

/**
 * One page of every customer, the most recent first.
 *
 * @param offset how many customers come before the first one on the page
 * @param total how many customers there are on all pages
 */
public record CustomerPage(List<CustomerMatch> customers, int offset, int total) {

    public CustomerPage {
        customers = List.copyOf(customers);
    }
}
