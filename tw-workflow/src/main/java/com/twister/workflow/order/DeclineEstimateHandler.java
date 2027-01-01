package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class DeclineEstimateHandler {

    private final OrderChanges changes;

    public DeclineEstimateHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(DeclineEstimate command) {
        changes.apply(
                Permission.ORDER_APPROVE_ESTIMATE,
                command.orderId(),
                (order, by, at) -> order.declineEstimate(command.expectedVersion(), command.reason(), by, at));
    }
}
