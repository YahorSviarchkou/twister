package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ProposeExtraWorkHandler {

    private final OrderChanges changes;
    private final ApprovalSettings settings;
    private final OfferedWork offered;

    public ProposeExtraWorkHandler(OrderChanges changes, ApprovalSettings settings, OfferedWork offered) {
        this.changes = changes;
        this.settings = settings;
        this.offered = offered;
    }

    public WorkItemId handle(ProposeExtraWork command) {
        return changes.applyAndGet(Permission.ORDER_DIAGNOSE, command.orderId(), (order, by, at) -> {
            offered.require(command.serviceTypeId(), command.parts());
            return order.proposeExtraWork(
                            command.serviceTypeId(), command.labour(), command.parts(), settings.policy(), by, at)
                    .id();
        });
    }
}
