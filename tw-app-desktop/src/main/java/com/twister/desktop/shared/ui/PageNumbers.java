package com.twister.desktop.shared.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Which page numbers a pager shows: the first, the last, and the current one with its neighbours. */
public final class PageNumbers {

    /** Stands for the pages left out between two numbers. */
    public static final int GAP = 0;

    private PageNumbers() {}

    /**
     * @param current counted from 1
     * @return the numbers in order, with {@link #GAP} where two or more pages are left out
     */
    public static List<Integer> around(int current, int pages) {
        var shown = new TreeSet<Integer>();
        shown.add(1);
        shown.add(pages);
        for (int page = Math.max(1, current - 1); page <= Math.min(pages, current + 1); page++) {
            shown.add(page);
        }
        List<Integer> numbers = new ArrayList<>();
        int before = 0;
        for (int page : shown) {
            if (page - before == 2) {
                // One page left out takes as much room as the gap would.
                numbers.add(page - 1);
            } else if (page - before > 2) {
                numbers.add(GAP);
            }
            numbers.add(page);
            before = page;
        }
        return numbers;
    }
}
