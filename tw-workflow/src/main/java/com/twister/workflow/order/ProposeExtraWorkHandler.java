package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ProposeExtraWorkHandler {

    private final OrderChanges changes;
    private final ApprovalSettings settings;

    public ProposeExtraWorkHandler(OrderChanges changes, ApprovalSettings settings) {
        this.changes = changes;
        this.settings = settings;
    }

    public WorkItemId handle(ProposeExtraWork command) {
        return changes.applyAndGet(
                Permission.ORDER_DIAGNOSE,
                command.orderId(),
                (order, by, at) -> order.proposeExtraWork(
                                command.expectedStatus(),
                                command.serviceTypeId(),
                                command.labour(),
                                command.parts(),
                                settings.policy(),
                                by,
                                at)
                        .id());
    }
}
