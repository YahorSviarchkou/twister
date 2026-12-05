package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class StartDiagnosisHandler {

    private final OrderChanges changes;

    public StartDiagnosisHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(StartDiagnosis command) {
        changes.apply(command.orderId(), (order, by, at) -> order.startDiagnosis(by, at));
    }
}
