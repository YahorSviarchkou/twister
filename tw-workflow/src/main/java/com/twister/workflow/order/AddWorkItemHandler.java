package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddWorkItemHandler {

    private final OrderChanges changes;
    private final ApprovalSettings settings;

    public AddWorkItemHandler(OrderChanges changes, ApprovalSettings settings) {
        this.changes = changes;
        this.settings = settings;
    }

    public WorkItemId handle(AddWorkItem command) {
        return changes.applyAndGet(
                Permission.ORDER_DIAGNOSE,
                command.orderId(),
                (order, by, at) -> order.addWorkItem(
                                command.serviceTypeId(), command.labour(), command.parts(), settings.policy(), by, at)
                        .id());
    }
}
