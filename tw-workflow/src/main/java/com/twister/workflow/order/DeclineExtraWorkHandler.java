package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class DeclineExtraWorkHandler {

    private final OrderChanges changes;

    public DeclineExtraWorkHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(DeclineExtraWork command) {
        changes.apply(
                Permission.ORDER_APPROVE_ESTIMATE,
                command.orderId(),
                (order, by, at) -> order.declineExtraWork(command.itemId(), command.note(), by, at));
    }
}
