package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ApproveExtraWorkHandler {

    private final OrderChanges changes;

    public ApproveExtraWorkHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ApproveExtraWork command) {
        changes.apply(
                Permission.ORDER_APPROVE_ESTIMATE,
                command.orderId(),
                (order, by, at) ->
                        order.approveExtraWork(command.itemId(), command.channel(), command.approvedBy(), by, at));
    }
}
