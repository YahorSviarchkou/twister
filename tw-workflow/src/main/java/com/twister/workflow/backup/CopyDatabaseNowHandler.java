package com.twister.workflow.backup;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class CopyDatabaseNowHandler {

    private final Backups backups;
    private final CurrentActor actor;
    private final AccessPolicy access;

    CopyDatabaseNowHandler(Backups backups, CurrentActor actor, AccessPolicy access) {
        this.backups = backups;
        this.actor = actor;
        this.access = access;
    }

    /** @return how it went: a place that failed has {@link BackupPlace#failingSince()} */
    public BackupStatus handle(CopyDatabaseNow command) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        backups.copyNow();
        return backups.status();
    }
}
