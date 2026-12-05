package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class HandOverOrderHandler {

    private final OrderChanges changes;

    public HandOverOrderHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(HandOverOrder command) {
        changes.apply(command.orderId(), (order, by, at) -> order.handOver(by, at));
    }
}
