package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeWorkItemStatusHandler {

    private final OrderChanges changes;

    public ChangeWorkItemStatusHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ChangeWorkItemStatus command) {
        changes.apply(
                command.orderId(), (order, by, at) -> order.changeWorkItem(command.itemId(), command.action(), by, at));
    }
}
