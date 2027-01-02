package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ReturnToDiagnosisHandler {

    private final OrderChanges changes;

    public ReturnToDiagnosisHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(ReturnToDiagnosis command) {
        changes.apply(
                Permission.ORDER_RETURN_TO_DIAGNOSIS,
                command.orderId(),
                (order, by, at) -> order.returnToDiagnosis(command.expectedVersion(), command.reason(), by, at));
    }
}
