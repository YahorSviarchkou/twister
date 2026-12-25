package com.twister.workflow.backup;

import java.nio.file.Path;

/** Copies of the database (tw-docs/adr/0009). They are made without being asked; this is what a person can do. */
public interface Backups {

    /** What is known without touching the second folder, which may be on a drive that is slow or not there. */
    BackupStatus status();

    /** Makes a copy and brings the second folder up to date. A failure shows in the {@link #status()}. */
    void copyNow();

    /**
     * Copies go to this folder too from now on, the first one at once.
     *
     * @param folder an existing folder, {@code null} for no second folder; copies already made stay where they are
     * @throws com.twister.domain.shared.DomainException {@code backup.folder.*} if the folder is not suitable; the one
     *     before it is kept
     */
    void useSecondFolder(Path folder);
}
