package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class HandOverOrderHandler {

    private final OrderChanges changes;

    public HandOverOrderHandler(OrderChanges changes) {
        this.changes = changes;
    }

    public void handle(HandOverOrder command) {
        PaymentEntry payment = command.payment();
        changes.apply(
                Permission.ORDER_HAND_OVER,
                command.orderId(),
                (order, by, at) -> order.handOver(
                        command.expectedVersion(),
                        payment == null ? null : payment.by(by, at),
                        command.debtReason(),
                        by,
                        at));
    }
}
