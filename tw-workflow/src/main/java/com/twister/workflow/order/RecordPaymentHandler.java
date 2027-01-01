package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RecordPaymentHandler {

    private final OrderChanges changes;

    public RecordPaymentHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(RecordPayment command) {
        changes.apply(
                Permission.ORDER_TAKE_PAYMENT,
                command.orderId(),
                (order, by, at) -> order.recordPayment(
                        command.expectedVersion(), command.entry().by(by, at)));
    }
}
