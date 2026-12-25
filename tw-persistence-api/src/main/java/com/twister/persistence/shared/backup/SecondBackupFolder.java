package com.twister.persistence.shared.backup;

import com.twister.domain.shared.DomainException;
import com.twister.workflow.backup.BackupPlace;
import com.twister.workflow.backup.BackupStatus;
import com.twister.workflow.backup.Backups;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link Backups} over the copies of {@link SqliteBackup}: brings the finished ones to a second folder the owner chose,
 * such as another drive, never the live database. The drive may be slow, away or full; that never holds up or fails
 * the copy beside the database.
 */
class SecondBackupFolder implements Backups {

    private static final Logger log = LoggerFactory.getLogger(SecondBackupFolder.class);

    private final SqliteBackup backup;
    private final BackupState state;
    private final Clock clock;
    private final Path mainDirectory;
    private final BackupRetention retention;
    private final BackupFolder main;

    SecondBackupFolder(SqliteBackup backup, BackupState state, Clock clock, BackupProperties properties) {
        this.backup = backup;
        this.state = state;
        this.clock = clock;
        this.mainDirectory = properties.directory();
        this.retention = properties.retention();
        this.main = new BackupFolder(mainDirectory, retention);
    }

    @Override
    public BackupStatus status() {
        Path second = state.folder();
        return new BackupStatus(
                new BackupPlace(mainDirectory, lastMainCopy(), state.instant(BackupState.MAIN_FAILING)),
                second == null
                        ? null
                        : new BackupPlace(
                                second,
                                state.instant(BackupState.SECOND_LAST),
                                state.instant(BackupState.SECOND_FAILING)));
    }

    @Override
    public void copyNow() {
        backup.create("manual");
        update();
    }

    @Override
    public synchronized void useSecondFolder(Path folder) {
        if (folder == null) {
            state.useFolder(null, null);
            return;
        }
        if (!folder.isAbsolute() || !Files.isDirectory(folder)) {
            throw new DomainException("backup.folder.missing");
        }
        if (insideDataFolder(folder)) {
            throw new DomainException("backup.folder.inside");
        }
        backup.create("manual");
        try {
            state.useFolder(folder, bringTo(folder).orElse(null));
        } catch (IOException | RuntimeException e) {
            log.warn("Could not copy to the chosen folder {}", folder, e);
            throw new DomainException("backup.folder.unusable");
        }
    }

    /** Brings the second folder, if there is one, up to date with the copies beside the database. */
    synchronized void update() {
        Path folder = state.folder();
        if (folder == null) {
            return;
        }
        try {
            bringTo(folder).ifPresent(state::secondCopied);
        } catch (IOException | RuntimeException e) {
            log.warn("Could not bring the copies to {}", folder, e);
            state.fails(BackupState.SECOND_FAILING, clock.instant());
        }
    }

    /**
     * Copies the newest ordinary copy, and those from before a migration, unless they are there.
     *
     * @return when the newest ordinary one was made
     */
    private Optional<Instant> bringTo(Path directory) throws IOException {
        // Never created: a missing folder means that the drive is away, and another one may have its letter.
        if (!Files.isDirectory(directory)) {
            throw new NotDirectoryException(directory.toString());
        }
        var second = new BackupFolder(directory, retention);
        Set<BackupName> there = new HashSet<>(second.copies());
        Optional<BackupName> newest = main.newestOrdinary();
        List<BackupName> wanted = main.copies().stream()
                .filter(copy -> !copy.ordinary() || newest.filter(copy::equals).isPresent())
                .filter(copy -> !there.contains(copy))
                .toList();
        for (BackupName copy : wanted) {
            Path source = main.file(copy);
            Path target = second.add(copy, unfinished -> {
                Files.copy(source, unfinished);
                if (Files.mismatch(source, unfinished) != -1) {
                    throw new IOException("The copy differs from " + source);
                }
            });
            log.info("Copy brought to {}", target);
        }
        return newest.map(this::instantOf);
    }

    private Instant lastMainCopy() {
        try {
            return Files.isDirectory(mainDirectory)
                    ? main.copies().stream().findFirst().map(this::instantOf).orElse(null)
                    : null;
        } catch (IOException e) {
            log.warn("Could not list the copies in {}", mainDirectory, e);
            return null;
        }
    }

    private Instant instantOf(BackupName copy) {
        return copy.at().atZone(clock.getZone()).toInstant();
    }

    // The folder that holds the folder of the copies: the same disk, and the app's own files.
    private boolean insideDataFolder(Path folder) {
        try {
            Path data = mainDirectory.toAbsolutePath().getParent();
            return data != null && folder.toRealPath().startsWith(data.toRealPath());
        } catch (IOException e) {
            log.warn("Could not compare {} with {}", folder, mainDirectory, e);
            return false;
        }
    }
}
