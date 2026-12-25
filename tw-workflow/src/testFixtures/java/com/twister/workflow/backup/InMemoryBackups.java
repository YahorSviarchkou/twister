package com.twister.workflow.backup;

import com.twister.domain.shared.DomainException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;

/** Copies nothing, only remembers when it would have; folders in {@link #broken} fail. */
public class InMemoryBackups implements Backups {

    public static final Path MAIN = Path.of("data", "backups");

    /** Folders that cannot be written at the moment. */
    public final Set<Path> broken = new HashSet<>();

    private final Clock clock;
    private BackupStatus status = new BackupStatus(new BackupPlace(MAIN, null, null), null);

    public InMemoryBackups(Clock clock) {
        this.clock = clock;
    }

    @Override
    public BackupStatus status() {
        return status;
    }

    @Override
    public void copyNow() {
        status = new BackupStatus(copyTo(status.main()), status.second() == null ? null : copyTo(status.second()));
    }

    @Override
    public void useSecondFolder(Path folder) {
        if (broken.contains(folder)) {
            throw new DomainException("backup.folder.unusable");
        }
        status = new BackupStatus(status.main(), folder == null ? null : copyTo(new BackupPlace(folder, null, null)));
    }

    private BackupPlace copyTo(BackupPlace place) {
        if (!broken.contains(place.folder())) {
            return new BackupPlace(place.folder(), clock.instant(), null);
        }
        return new BackupPlace(
                place.folder(),
                place.lastCopy(),
                place.failingSince() == null ? clock.instant() : place.failingSince());
    }
}
