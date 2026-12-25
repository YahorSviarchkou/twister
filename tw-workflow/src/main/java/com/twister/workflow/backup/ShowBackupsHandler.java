package com.twister.workflow.backup;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ShowBackupsHandler {

    private final Backups backups;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ShowBackupsHandler(Backups backups, CurrentActor actor, AccessPolicy access) {
        this.backups = backups;
        this.actor = actor;
        this.access = access;
    }

    public BackupStatus handle(ShowBackups query) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        return backups.status();
    }
}
