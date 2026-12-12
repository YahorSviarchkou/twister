package com.twister.desktop;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * An exclusive lock of the operating system on {@value #FILE_NAME} in the data folder, so that one process at a time
 * uses the database, the backups, the log and the window state (tw-docs/adr/0009). The operating system releases it
 * when the process ends, also when it crashes, so a stale file blocks nothing.
 */
final class DataFolderLock implements AutoCloseable {

    static final String FILE_NAME = "twister.lock";

    // Kept for the life of the process. Several contexts of one JVM, as tests start them, share the lock.
    private static final Map<Path, DataFolderLock> HELD = new HashMap<>();

    private final Path folder;
    private final FileChannel channel;

    private DataFolderLock(Path folder, FileChannel channel) {
        this.folder = folder;
        this.channel = channel;
    }

    /**
     * Takes the lock of an existing folder, or finds that another process holds it.
     *
     * @return empty when the folder is locked by another process, or by another lock of this JVM
     */
    static Optional<DataFolderLock> tryAcquire(Path folder) throws IOException {
        // The real path, so that two spellings of one folder (case, "..", a junction) are the same lock in HELD.
        Path canonical = folder.toRealPath();
        var channel =
                FileChannel.open(canonical.resolve(FILE_NAME), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock = null;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            // Held through another channel of this JVM. Closing this one can release that lock on some systems
            // (see FileChannel), which is why holdForProcess() asks HELD first.
        } catch (IOException | RuntimeException e) {
            channel.close();
            throw e;
        }
        if (lock == null) {
            channel.close();
            return Optional.empty();
        }
        return Optional.of(new DataFolderLock(canonical, channel));
    }

    /**
     * Takes the lock until the process ends, unless this process already holds it.
     *
     * @return {@code false} when another process holds it
     */
    static synchronized boolean holdForProcess(Path folder) throws IOException {
        Path canonical = folder.toRealPath();
        if (HELD.containsKey(canonical)) {
            return true;
        }
        Optional<DataFolderLock> lock = tryAcquire(canonical);
        lock.ifPresent(held -> HELD.put(canonical, held));
        return lock.isPresent();
    }

    /** The real path of the folder. */
    Path folder() {
        return folder;
    }

    /** Releases the lock; the file stays, as another process may already have opened it. */
    @Override
    public void close() throws IOException {
        channel.close();
    }
}
