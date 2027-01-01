package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RecordCustomerToldHandler {

    private final OrderChanges changes;

    public RecordCustomerToldHandler(OrderChanges changes) {
        this.changes = changes;
    }

    /** Whoever hands the vehicle over also asks the customer to come for it, so that permission covers it. */
    public void handle(RecordCustomerTold command) {
        changes.apply(
                Permission.ORDER_HAND_OVER,
                command.orderId(),
                (order, by, at) -> order.recordCustomerTold(command.channel(), by, at));
    }
}
