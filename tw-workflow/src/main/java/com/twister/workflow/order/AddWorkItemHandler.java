package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddWorkItemHandler {

    private final OrderChanges changes;

    public AddWorkItemHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public WorkItemId handle(AddWorkItem command) {
        return changes.applyAndGet(
                Permission.ORDER_DIAGNOSE,
                command.orderId(),
                (order, by, at) -> order.addWorkItem(command.serviceTypeId(), command.labour(), command.parts(), by, at)
                        .id());
    }
}
