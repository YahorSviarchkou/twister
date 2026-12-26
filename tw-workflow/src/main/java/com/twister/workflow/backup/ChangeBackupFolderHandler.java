package com.twister.workflow.backup;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeBackupFolderHandler {

    private final Backups backups;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ChangeBackupFolderHandler(Backups backups, CurrentActor actor, AccessPolicy access) {
        this.backups = backups;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @throws com.twister.domain.shared.DomainException {@code backup.folder.*} if the folder cannot take copies; the
     *     one before it is kept
     */
    public BackupStatus handle(ChangeBackupFolder command) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        backups.useSecondFolder(command.folder());
        return backups.status();
    }
}
