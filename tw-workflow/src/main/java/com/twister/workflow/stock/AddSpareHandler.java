package com.twister.workflow.stock;

import com.twister.domain.reference.Spare;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.stock.SpareChanges.SpareDetails;

@UseCase
public class AddSpareHandler {

    private final SpareDao spares;
    private final SpareChanges changes;

    AddSpareHandler(SpareDao spares, SpareChanges changes) {
        this.spares = spares;
        this.changes = changes;
    }

    /**
     * @return the id of the new spare
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the spares
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or wrong, or the name is taken
     */
    public long handle(AddSpare command) {
        changes.requireManager();
        Spare spare = changes.checked(
                new Spare(),
                new SpareDetails(
                        command.name(),
                        command.typeId(),
                        command.brandId(),
                        command.description(),
                        command.price(),
                        command.stockQuantity()));
        return spares.save(spare).getId();
    }
}
