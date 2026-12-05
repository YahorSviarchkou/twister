package com.twister.workflow.order;

import java.util.List;

/**
 * One page of the order board.
 *
 * @param total how many orders match the filter in all pages
 */
public record Board(List<BoardRow> rows, int total) {

    public Board {
        rows = List.copyOf(rows);
    }
}
