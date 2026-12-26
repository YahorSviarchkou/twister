package com.twister.workflow.backup;

import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.shared.CurrentActor;
import java.time.Clock;

/** The backup use cases wired by hand over an in-memory port, acting for the given session. */
public class BackupTestWorkflow {

    public final InMemoryBackups backups;
    public final InMemoryRestores restores = new InMemoryRestores();

    public final ShowBackupsHandler show;
    public final CopyDatabaseNowHandler copyNow;
    public final ChangeBackupFolderHandler changeFolder;
    public final ListDatabaseCopiesHandler copies;
    public final PrepareRestoreHandler prepareRestore;

    public BackupTestWorkflow(CurrentActor session, Clock clock) {
        var access = new RolePermissions();
        backups = new InMemoryBackups(clock);
        show = new ShowBackupsHandler(backups, session, access);
        copyNow = new CopyDatabaseNowHandler(backups, session, access);
        changeFolder = new ChangeBackupFolderHandler(backups, session, access);
        copies = new ListDatabaseCopiesHandler(restores, session, access);
        prepareRestore = new PrepareRestoreHandler(restores, session, access);
    }
}
