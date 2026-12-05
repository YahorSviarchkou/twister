package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class CloseWithoutRepairHandler {

    private final OrderChanges changes;

    public CloseWithoutRepairHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(CloseWithoutRepair command) {
        changes.apply(
                Permission.ORDER_DIAGNOSE, command.orderId(), (order, by, at) -> order.closeWithoutRepair(by, at));
    }
}
