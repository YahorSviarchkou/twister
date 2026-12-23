package com.twister.workflow.order;

import java.time.LocalDate;
import java.util.List;

/** Workshop counts and the first rows of the due and waiting-for-parts lists. */
public record Summary(LocalDate today, OrderCounts counts, List<BoardRow> due, List<BoardRow> waiting) {

    public Summary {
        due = List.copyOf(due);
        waiting = List.copyOf(waiting);
    }
}
