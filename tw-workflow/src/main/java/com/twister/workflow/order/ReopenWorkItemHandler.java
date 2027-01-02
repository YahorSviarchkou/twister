package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.stock.PartsStock;

@UseCase
public class ReopenWorkItemHandler {

    private final OrderChanges changes;
    private final PartsStock stock;

    public ReopenWorkItemHandler(OrderChanges changes, PartsStock stock) {
        this.changes = changes;
        this.stock = stock;
    }

    /** Reopening the item puts the parts it took back in stock. */
    public void handle(ReopenWorkItem command) {
        changes.apply(Permission.WORK_ITEM_CHANGE, command.orderId(), (order, by, at) -> {
            order.reopenWorkItem(command.itemId(), command.expectedVersion(), command.reason(), by, at);
            stock.putBack(command.itemId(), by, at);
        });
    }
}
