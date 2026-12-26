package com.twister.workflow.backup;

import java.time.Instant;

/**
 * Where the copies of the database are and how old they are.
 *
 * @param main beside the database, {@code null} in an app that makes no copies
 * @param second the folder the owner chose in addition, such as another drive; {@code null} without one
 */
public record BackupStatus(BackupPlace main, BackupPlace second) {

    public boolean overdue(Instant now) {
        return main != null && main.overdue(now) || second != null && second.overdue(now);
    }
}
