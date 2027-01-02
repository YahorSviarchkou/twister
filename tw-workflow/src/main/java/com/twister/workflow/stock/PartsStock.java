package com.twister.workflow.stock;

import com.twister.domain.access.UserId;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.reference.Spare;
import com.twister.domain.stock.StockMovement;
import com.twister.workflow.dao.reference.SpareDao;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * Takes the parts of finished work off the stock and puts them back when the work is reopened; see
 * tw-docs/adr/0014-parts-written-off-with-the-work.md. Called inside the use case that moves the work item, so the
 * order and the stock are stored together or not at all.
 */
@Component
public class PartsStock {

    private final SpareDao spares;
    private final StockMovements movements;

    public PartsStock(SpareDao spares, StockMovements movements) {
        this.spares = spares;
        this.movements = movements;
    }

    /** @return the spares the stock had too few of, which never stops the work */
    public List<PartShortage> writeOff(WorkItemId workItem, List<PartLine> parts, UserId by, Instant at) {
        // One spare may stand in several lines; together they may need more than there is.
        Map<Long, Integer> used = new TreeMap<>();
        parts.forEach(part -> used.merge(part.spareId(), part.quantity(), Integer::sum));
        List<PartShortage> shortages = new ArrayList<>();
        used.forEach((spareId, pieces) -> stored(spareId).ifPresent(spare -> {
            int inStock = SpareRow.stockOf(spare);
            StockMovement movement = StockMovement.writeOff(spareId, workItem, pieces, inStock, by, at);
            move(spare, movement);
            if (movement.missing() > 0) {
                shortages.add(new PartShortage(spare.getName(), pieces, inStock));
            }
        }));
        return shortages;
    }

    /**
     * Returns exactly what the work item took and still holds: nothing for work finished before parts were written
     * off, and not the pieces that were missing then.
     */
    public void putBack(WorkItemId workItem, UserId by, Instant at) {
        Map<Long, Integer> held = new TreeMap<>();
        movements.of(workItem).forEach(movement -> held.merge(movement.spareId(), -movement.change(), Integer::sum));
        held.forEach((spareId, pieces) -> {
            if (pieces > 0) {
                stored(spareId)
                        .ifPresent(spare -> move(spare, StockMovement.putBack(spareId, workItem, pieces, by, at)));
            }
        });
    }

    // Spares are never deleted, so the storage always has the one a part line names.
    private Optional<Spare> stored(long spareId) {
        return spares.findById(spareId);
    }

    private void move(Spare spare, StockMovement movement) {
        if (movement.change() != 0) {
            spares.save(spare.toBuilder()
                    .warehouseQuantity(SpareRow.stockOf(spare) + movement.change())
                    .build());
        }
        movements.record(movement);
    }
}
