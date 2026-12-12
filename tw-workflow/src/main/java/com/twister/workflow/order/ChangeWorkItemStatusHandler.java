package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeWorkItemStatusHandler {

    private final OrderChanges changes;

    public ChangeWorkItemStatusHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ChangeWorkItemStatus command) {
        changes.apply(
                Permission.WORK_ITEM_CHANGE,
                command.orderId(),
                (order, by, at) -> order.changeWorkItem(
                        command.itemId(),
                        command.expectedStatus(),
                        command.action(),
                        command.expectedVersion(),
                        by,
                        at));
    }
}
