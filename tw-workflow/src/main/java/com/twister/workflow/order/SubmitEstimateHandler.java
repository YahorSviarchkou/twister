package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class SubmitEstimateHandler {

    private final OrderChanges changes;
    private final ApprovalSettings settings;

    public SubmitEstimateHandler(OrderChanges changes, ApprovalSettings settings) {
        this.changes = changes;
        this.settings = settings;
    }

    public void handle(SubmitEstimate command) {
        changes.apply(
                Permission.ORDER_DIAGNOSE,
                command.orderId(),
                (order, by, at) -> order.submitEstimate(settings.policy(), by, at));
    }
}
