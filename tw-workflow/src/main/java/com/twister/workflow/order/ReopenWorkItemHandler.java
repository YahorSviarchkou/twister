package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ReopenWorkItemHandler {

    private final OrderChanges changes;

    public ReopenWorkItemHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ReopenWorkItem command) {
        changes.apply(
                Permission.WORK_ITEM_CHANGE,
                command.orderId(),
                (order, by, at) ->
                        order.reopenWorkItem(command.itemId(), command.expectedVersion(), command.reason(), by, at));
    }
}
