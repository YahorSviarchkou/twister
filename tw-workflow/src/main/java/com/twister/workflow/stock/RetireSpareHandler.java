package com.twister.workflow.stock;

import com.twister.domain.reference.Spare;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RetireSpareHandler {

    private final SpareDao spares;
    private final SpareChanges changes;

    RetireSpareHandler(SpareDao spares, SpareChanges changes) {
        this.spares = spares;
        this.changes = changes;
    }

    /**
     * Doing it twice changes nothing.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the spares
     * @throws NotFoundException if the spare does not exist
     */
    public void handle(RetireSpare command) {
        changes.requireManager();
        Spare stored = spares.findById(command.id()).orElseThrow(() -> new NotFoundException("spare", command.id()));
        if (stored.isRetired() != command.retired()) {
            spares.save(stored.toBuilder().retired(command.retired()).build());
        }
    }
}
