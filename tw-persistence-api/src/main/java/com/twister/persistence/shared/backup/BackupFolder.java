package com.twister.persistence.shared.backup;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A folder of finished copies. A file gets the name of a copy only once it is complete, and files with other names are
 * left alone.
 */
class BackupFolder {

    /** Writes a copy to the given file, which does not exist yet, and checks it. */
    @FunctionalInterface
    interface Writer<E extends Exception> {
        void write(Path unfinished) throws E, IOException;
    }

    private static final Logger log = LoggerFactory.getLogger(BackupFolder.class);

    private final Path directory;
    private final BackupRetention retention;

    BackupFolder(Path directory, BackupRetention retention) {
        this.directory = directory;
        this.retention = retention;
    }

    /** Adds a copy, then deletes the ones that expired. A copy that could not be written leaves nothing behind. */
    <E extends Exception> Path add(BackupName name, Writer<E> writer) throws E, IOException {
        deleteUnfinished();
        Path target = directory.resolve(name.toString());
        Path unfinished = directory.resolve(name + BackupName.UNFINISHED);
        try {
            writer.write(unfinished);
            // Not flushed by whoever wrote it, and a power cut after the rename must not leave half a copy.
            try (var channel = FileChannel.open(unfinished, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(unfinished, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(unfinished);
        }
        deleteExpired(name);
        return target;
    }

    /** The copies here, the newest first. */
    List<BackupName> copies() throws IOException {
        return files().stream()
                .flatMap(file -> BackupName.of(file).stream())
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    Optional<BackupName> newestOrdinary() throws IOException {
        return copies().stream().filter(BackupName::ordinary).findFirst();
    }

    Path file(BackupName copy) {
        return directory.resolve(copy.toString());
    }

    // Left by a crash in the middle of a copy.
    private void deleteUnfinished() {
        try {
            for (Path file : files()) {
                if (BackupName.isUnfinished(file)) {
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not delete unfinished copies in {}", directory, e);
        }
    }

    /**
     * The new copy is good whatever happens here, so a file that cannot be deleted is only logged.
     *
     * @param made the copy just made: it stays even if the clock was set back and others look newer
     */
    private void deleteExpired(BackupName made) {
        try {
            for (BackupName expired : retention.expired(copies())) {
                if (!expired.equals(made)) {
                    Files.deleteIfExists(file(expired));
                }
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not delete old copies in {}", directory, e);
        }
    }

    private List<Path> files() throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }
}
