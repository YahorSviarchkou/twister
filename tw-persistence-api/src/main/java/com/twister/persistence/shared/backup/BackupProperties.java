package com.twister.persistence.shared.backup;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Copies of the SQLite file (tw-docs/adr/0009). Without a {@code directory} nothing is copied.
 *
 * @param directory where the copies go
 * @param keep how many copies stay, besides those made before a migration; older ones are deleted
 * @param onStartup copy at every start; the copy before a pending migration does not depend on it
 * @param onExit copy when the app closes
 * @param interval copy this often while the app runs; zero turns it off
 */
@ConfigurationProperties("twister.backup")
public record BackupProperties(
        Path directory,
        @DefaultValue("14") int keep,
        @DefaultValue("true") boolean onStartup,
        @DefaultValue("true") boolean onExit,
        @DefaultValue("24h") Duration interval) {

    public BackupProperties {
        if (keep < 1) {
            throw new IllegalArgumentException("twister.backup.keep must be at least 1, was " + keep);
        }
        if (interval.isNegative()) {
            throw new IllegalArgumentException("twister.backup.interval must not be negative, was " + interval);
        }
    }
}
