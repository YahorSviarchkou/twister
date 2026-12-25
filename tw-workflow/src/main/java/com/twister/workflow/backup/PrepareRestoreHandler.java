package com.twister.workflow.backup;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class PrepareRestoreHandler {

    private final DatabaseRestores restores;
    private final CurrentActor actor;
    private final AccessPolicy access;

    PrepareRestoreHandler(DatabaseRestores restores, CurrentActor actor, AccessPolicy access) {
        this.restores = restores;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @throws com.twister.domain.shared.DomainException {@code backup.restore.*} if the file cannot be restored;
     *     nothing is changed then
     */
    public void handle(PrepareRestore command) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        restores.prepare(command.file());
    }
}
