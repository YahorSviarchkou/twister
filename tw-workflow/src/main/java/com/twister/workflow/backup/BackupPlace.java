package com.twister.workflow.backup;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

/**
 * A folder that receives copies of the database, and how that has been going.
 *
 * @param lastCopy when the newest good copy there was made, {@code null} without one
 * @param failingSince the first failure after the last success, {@code null} while copying works
 */
public record BackupPlace(Path folder, Instant lastCopy, Instant failingSince) {

    static final Duration TOLERATED = Duration.ofDays(2);

    /**
     * Whether copying has not worked for two days, so that the owner has to act. A workshop that was closed longer is
     * not overdue: its next start makes a copy.
     */
    public boolean overdue(Instant now) {
        if (failingSince == null) {
            return false;
        }
        Instant without = lastCopy == null ? failingSince : lastCopy;
        return Duration.between(without, now).compareTo(TOLERATED) >= 0;
    }
}
