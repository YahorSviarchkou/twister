package com.twister.workflow.stock;

import com.twister.domain.order.WorkItemId;
import com.twister.domain.stock.StockMovement;
import java.util.ArrayList;
import java.util.List;

public class InMemoryStockMovements implements StockMovements {

    private final List<StockMovement> recorded = new ArrayList<>();

    @Override
    public void record(StockMovement movement) {
        recorded.add(movement);
    }

    @Override
    public List<StockMovement> of(WorkItemId workItem) {
        return recorded.stream()
                .filter(movement -> movement.workItemId().equals(workItem))
                .toList();
    }
}
