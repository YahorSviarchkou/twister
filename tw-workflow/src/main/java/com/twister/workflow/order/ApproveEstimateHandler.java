package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ApproveEstimateHandler {

    private final OrderChanges changes;

    public ApproveEstimateHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ApproveEstimate command) {
        changes.apply(
                Permission.ORDER_APPROVE_ESTIMATE,
                command.orderId(),
                (order, by, at) -> order.approveEstimate(
                        command.expectedVersion(), command.channel(), command.approvedBy(), by, at));
    }
}
