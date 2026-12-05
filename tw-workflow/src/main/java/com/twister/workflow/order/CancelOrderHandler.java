package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class CancelOrderHandler {

    private final OrderChanges changes;

    public CancelOrderHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(CancelOrder command) {
        changes.apply(command.orderId(), (order, by, at) -> order.cancel(command.reason(), by, at));
    }
}
