package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddWorkItemHandler {

    private final OrderChanges changes;
    private final OfferedWork offered;

    public AddWorkItemHandler(OrderChanges changes, OfferedWork offered) {
        this.changes = changes;
        this.offered = offered;
    }

    public WorkItemId handle(AddWorkItem command) {
        return changes.applyAndGet(Permission.ORDER_DIAGNOSE, command.orderId(), (order, by, at) -> {
            offered.require(command.serviceTypeId(), command.parts());
            return order.addWorkItem(command.serviceTypeId(), command.labour(), command.parts(), by, at)
                    .id();
        });
    }
}
