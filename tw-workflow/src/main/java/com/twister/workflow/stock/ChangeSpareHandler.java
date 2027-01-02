package com.twister.workflow.stock;

import com.twister.domain.reference.Spare;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.stock.SpareChanges.SpareDetails;

@UseCase
public class ChangeSpareHandler {

    private final SpareDao spares;
    private final SpareChanges changes;

    ChangeSpareHandler(SpareDao spares, SpareChanges changes) {
        this.spares = spares;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the spares
     * @throws NotFoundException if the spare does not exist
     * @throws StaleStockException if the owner entered a new count and the stock is not the one they saw
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or wrong, or the name is taken
     */
    public void handle(ChangeSpare command) {
        changes.requireManager();
        Spare stored = spares.findById(command.id()).orElseThrow(() -> new NotFoundException("spare", command.id()));
        spares.save(changes.checked(
                stored,
                new SpareDetails(
                        command.name(),
                        command.typeId(),
                        command.brandId(),
                        command.description(),
                        command.price(),
                        stock(command, SpareRow.stockOf(stored)))));
    }

    private static int stock(ChangeSpare command, int current) {
        if (command.stockQuantity() == command.seenStockQuantity()) {
            return current;
        }
        if (command.seenStockQuantity() != current) {
            throw new StaleStockException(current);
        }
        return command.stockQuantity();
    }
}
