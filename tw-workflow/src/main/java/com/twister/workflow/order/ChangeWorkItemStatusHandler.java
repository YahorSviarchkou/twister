package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.WorkItemAction;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.stock.PartShortage;
import com.twister.workflow.stock.PartsStock;
import java.util.List;

@UseCase
public class ChangeWorkItemStatusHandler {

    private final OrderChanges changes;
    private final PartsStock stock;

    public ChangeWorkItemStatusHandler(OrderChanges changes, PartsStock stock) {
        this.changes = changes;
        this.stock = stock;
    }

    /**
     * Finishing the item takes its parts off the stock.
     *
     * @return the parts the stock had too few of: a warning, the item is finished all the same
     */
    public List<PartShortage> handle(ChangeWorkItemStatus command) {
        return changes.applyAndGet(Permission.WORK_ITEM_CHANGE, command.orderId(), (order, by, at) -> {
            order.changeWorkItem(
                    command.itemId(), command.expectedStatus(), command.action(), command.expectedVersion(), by, at);
            return command.action() == WorkItemAction.FINISH
                    ? stock.writeOff(
                            command.itemId(), order.item(command.itemId()).parts(), by, at)
                    : List.of();
        });
    }
}
