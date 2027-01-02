package com.twister.workflow.stock;

import com.twister.domain.order.WorkItemId;
import com.twister.domain.stock.StockMovement;
import java.util.List;

/** The record of what repairs took from the stock and put back. Entries are only added. */
public interface StockMovements {

    void record(StockMovement movement);

    /** What the work item moved, the oldest first. */
    List<StockMovement> of(WorkItemId workItem);
}
