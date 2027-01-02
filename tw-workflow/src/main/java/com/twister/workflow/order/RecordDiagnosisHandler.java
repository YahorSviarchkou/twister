package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RecordDiagnosisHandler {

    private final OrderChanges changes;

    public RecordDiagnosisHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(RecordDiagnosis command) {
        changes.apply(
                Permission.ORDER_DIAGNOSE,
                command.orderId(),
                (order, by, at) -> order.recordDiagnosis(command.seen(), command.findings(), command.fee(), by, at));
    }
}
