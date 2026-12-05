package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class StartDiagnosisHandler {

    private final OrderChanges changes;

    public StartDiagnosisHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(StartDiagnosis command) {
        changes.apply(Permission.ORDER_DIAGNOSE, command.orderId(), (order, by, at) -> order.startDiagnosis(by, at));
    }
}
