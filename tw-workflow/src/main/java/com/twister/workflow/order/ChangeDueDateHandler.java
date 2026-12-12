package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;

@UseCase
public class ChangeDueDateHandler {

    private final OrderChanges changes;
    private final Clock clock;

    public ChangeDueDateHandler(OrderChanges changes, Clock clock) {
        this.changes = changes;
        this.clock = clock;
    }

    /**
     * Moves the due date of an order that is not handed over or cancelled. The front desk promises the date at intake,
     * so the intake permission covers moving it.
     */
    public void handle(ChangeDueDate command) {
        changes.apply(
                Permission.ORDER_ACCEPT,
                command.orderId(),
                (order, by, at) -> order.changeDueDate(
                        command.expectedDueDate(),
                        command.dueDate(),
                        LocalDate.ofInstant(at, clock.getZone()),
                        by,
                        at));
    }
}
