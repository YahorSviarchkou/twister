package com.twister.persistence.shared.backup;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Copies of the SQLite file (tw-docs/adr/0009). Without a {@code directory} nothing is copied.
 *
 * @param directory where the copies go
 * @param database the SQLite file itself, to restore a copy in its place; without it nothing can be restored
 * @param stateFile remembers the second folder and since when copying fails; without it only while the app runs
 * @param keepDays of how many days the newest copy stays, counting days that have one
 * @param keepWeeks of how many weeks one copy stays, counting weeks that have one
 * @param onStartup copy at every start; the copy before a pending migration does not depend on it
 * @param onExit copy when the app closes
 * @param interval copy this often while the app runs; zero turns it off
 */
@ConfigurationProperties("twister.backup")
public record BackupProperties(
        Path directory,
        Path database,
        Path stateFile,
        @DefaultValue("14") int keepDays,
        @DefaultValue("9") int keepWeeks,
        @DefaultValue("true") boolean onStartup,
        @DefaultValue("true") boolean onExit,
        @DefaultValue("24h") Duration interval) {

    public BackupProperties {
        if (keepDays < 1) {
            throw new IllegalArgumentException("twister.backup.keep-days must be at least 1, was " + keepDays);
        }
        if (keepWeeks < 0) {
            throw new IllegalArgumentException("twister.backup.keep-weeks must not be negative, was " + keepWeeks);
        }
        if (interval.isNegative()) {
            throw new IllegalArgumentException("twister.backup.interval must not be negative, was " + interval);
        }
    }

    BackupRetention retention() {
        return new BackupRetention(keepDays, keepWeeks);
    }
}
