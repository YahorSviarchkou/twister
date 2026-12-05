package com.twister.workflow.order;

import com.twister.workflow.shared.UseCase;

@UseCase
public class RecordDiagnosisHandler {

    private final OrderChanges changes;

    public RecordDiagnosisHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(RecordDiagnosis command) {
        changes.apply(
                command.orderId(), (order, by, at) -> order.recordDiagnosis(command.findings(), command.fee(), by, at));
    }
}
