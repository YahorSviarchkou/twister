package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class CancelOrderHandler {

    private final OrderChanges changes;

    public CancelOrderHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(CancelOrder command) {
        changes.apply(
                Permission.ORDER_CANCEL,
                command.orderId(),
                (order, by, at) -> order.cancel(command.expectedVersion(), command.reason(), by, at));
    }
}
