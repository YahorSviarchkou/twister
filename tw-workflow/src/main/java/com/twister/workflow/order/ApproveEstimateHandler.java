package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class ApproveEstimateHandler {

    private final OrderChanges changes;

    public ApproveEstimateHandler(OrderChanges changes) {
        this.changes = changes;
    }

    // TODO(discuss): anyone signed in may record an approval until users have roles and permissions.
    public void handle(ApproveEstimate command) {
        changes.apply(
                command.orderId(),
                (order, by, at) -> order.approveEstimate(command.channel(), command.approvedBy(), by, at));
    }
}
