package com.twister.domain.stock;

import com.twister.domain.access.UserId;
import com.twister.domain.order.WorkItemId;
import java.time.Instant;
import java.util.Objects;

/**
 * One change of a spare's stock by a repair, never changed or deleted afterwards; see
 * tw-docs/adr/0014-parts-written-off-with-the-work.md. The order is the one the work item belongs to.
 *
 * @param change pieces added to the stock: negative when a finished work item took them, positive when it was reopened
 * @param missing pieces the work item used beyond what the stock had, so nobody could write them off
 */
public record StockMovement(long spareId, WorkItemId workItemId, int change, int missing, UserId by, Instant at) {

    public StockMovement {
        Objects.requireNonNull(workItemId, "workItemId");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (missing < 0 || change == 0 && missing == 0 || change > 0 && missing > 0) {
            throw new IllegalArgumentException("No movement of stock: change " + change + ", missing " + missing);
        }
    }

    /** Takes what a finished work item used; of a spare the stock has too few of, it takes what is there. */
    public static StockMovement writeOff(
            long spareId, WorkItemId workItemId, int used, int inStock, UserId by, Instant at) {
        int taken = Math.min(used, inStock);
        return new StockMovement(spareId, workItemId, -taken, used - taken, by, at);
    }

    /** Returns the pieces an earlier write-off took. */
    public static StockMovement putBack(long spareId, WorkItemId workItemId, int pieces, UserId by, Instant at) {
        return new StockMovement(spareId, workItemId, pieces, 0, by, at);
    }
}
