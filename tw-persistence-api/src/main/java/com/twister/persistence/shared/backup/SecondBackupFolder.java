package com.twister.persistence.shared.backup;

import com.twister.domain.shared.DomainException;
import com.twister.workflow.backup.BackupPlace;
import com.twister.workflow.backup.BackupStatus;
import com.twister.workflow.backup.Backups;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link Backups} over the copies of {@link SqliteBackup}: brings the finished ones to a second folder the owner chose,
 * such as another drive, never the live database. The drive may be slow, away or full; that never holds up or fails
 * the copy beside the database.
 */
class SecondBackupFolder implements Backups {

    private static final Logger log = LoggerFactory.getLogger(SecondBackupFolder.class);

    // How long another update of the same folder may take before the drive counts as hanging.
    private static final Duration BUSY = Duration.ofSeconds(10);

    private final SqliteBackup backup;
    private final BackupState state;
    private final Clock clock;
    private final Path mainDirectory;
    private final BackupRetention retention;
    private final BackupFolder main;
    private final Map<Path, Lock> locks = new ConcurrentHashMap<>();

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
    public void useSecondFolder(Path folder) {
        if (folder == null) {
            remember(null, null);
            return;
        }
        if (!folder.isAbsolute() || !Files.isDirectory(folder)) {
            throw new DomainException("backup.folder.missing");
        }
        if (insideDataFolder(folder)) {
            throw new DomainException("backup.folder.inside");
        }
        backup.create("manual");
        var reached = new AtomicReference<Instant>();
        try {
            bringTo(folder, reached::set);
        } catch (IOException | RuntimeException e) {
            log.warn("Could not copy to the chosen folder {}", folder, e);
            throw new DomainException("backup.folder.unusable");
        }
        remember(folder, reached.get());
    }

    private void remember(Path folder, Instant lastCopy) {
        try {
            state.useFolder(folder, lastCopy);
        } catch (IOException e) {
            log.warn("Could not remember the second folder {}", folder, e);
            throw new DomainException("backup.folder.notSaved");
        }
    }

    /**
     * Brings the second folder, if there is one, up to date with the copies beside the database. May take as long as
     * the drive does not answer: call it on a thread nothing else waits for.
     */
    void update() {
        Path folder = state.folder();
        if (folder == null) {
            return;
        }
        try {
            bringTo(folder, lastCopy -> state.secondReached(folder, lastCopy));
            state.secondWorks(folder);
        } catch (IOException | RuntimeException e) {
            log.warn("Could not bring the copies to {}", folder, e);
            state.secondFails(folder, clock.instant());
        }
    }

    /**
     * Copies what is missing there, also from the days the drive was away; the newest first, as the drive may go again.
     *
     * @param onReached receives the time of the newest copy there, after each one
     */
    private void bringTo(Path directory, Consumer<Instant> onReached) throws IOException {
        // One lock per folder: a drive that hangs must not keep the owner from choosing another one.
        Lock lock = locks.computeIfAbsent(directory, any -> new ReentrantLock());
        try {
            if (!lock.tryLock(BUSY.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IOException("Copying to " + directory + " is still under way");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Stopped while waiting for " + directory);
        }
        try {
            // Never created: a missing folder means that the drive is away, and another one may have its letter.
            if (!Files.isDirectory(directory)) {
                throw new NotDirectoryException(directory.toString());
            }
            var second = new BackupFolder(directory, retention);
            for (BackupName copy : missingIn(second)) {
                Path source = main.file(copy);
                try {
                    second.add(copy, unfinished -> copyWhole(source, unfinished));
                } catch (NoSuchFileException e) {
                    if (Files.exists(source)) {
                        throw e;
                    }
                    // It expired beside the database meanwhile.
                    continue;
                }
                log.info("Copy {} brought to {}", copy, directory);
                newest(second).ifPresent(onReached);
            }
            newest(second).ifPresent(onReached);
        } finally {
            lock.unlock();
        }
    }

    /** Without those that would expire there at once. */
    private List<BackupName> missingIn(BackupFolder second) throws IOException {
        List<BackupName> there = second.copies();
        List<BackupName> here = main.copies();
        Set<BackupName> all = new HashSet<>(there);
        all.addAll(here);
        List<BackupName> expired = retention.expired(all);
        return here.stream()
                .filter(copy -> !there.contains(copy) && !expired.contains(copy))
                .toList();
    }

    private static void copyWhole(Path source, Path unfinished) throws IOException {
        Files.copy(source, unfinished);
        if (Files.mismatch(source, unfinished) != -1) {
            throw new IOException("The copy differs from " + source);
        }
    }

    /** When the newest copy was made; one dated ahead of now is from a wrong clock and says nothing. */
    private Optional<Instant> newest(BackupFolder folder) throws IOException {
        Instant now = clock.instant();
        return folder.copies().stream()
                .map(copy -> copy.at().atZone(clock.getZone()).toInstant())
                .filter(at -> !at.isAfter(now))
                .findFirst();
    }

    private Instant lastMainCopy() {
        try {
            return Files.isDirectory(mainDirectory) ? newest(main).orElse(null) : null;
        } catch (IOException e) {
            log.warn("Could not list the copies in {}", mainDirectory, e);
            return null;
        }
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
