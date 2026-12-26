package com.twister.persistence.shared.backup;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The second folder and since when copying fails, in a properties file beside the database. Not in the database: the
 * folder belongs to this PC, a restored copy must not bring back an old one, and it has to be known when the database
 * is lost.
 */
class BackupState {

    static final String MAIN_FAILING = "main.failing-since";
    static final String SECOND_FOLDER = "second.folder";
    static final String SECOND_LAST = "second.last-copy";
    static final String SECOND_FAILING = "second.failing-since";

    private static final Logger log = LoggerFactory.getLogger(BackupState.class);

    private final Path file;
    private final Properties values = new Properties();

    /** @param file {@code null} to remember only while the app runs */
    BackupState(Path file) {
        this.file = file;
        if (file == null) {
            return;
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(in);
        } catch (NoSuchFileException e) {
            log.debug("No backup state in {} yet", file);
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Ignoring the unreadable backup state file {}", file, e);
        }
    }

    synchronized Path folder() {
        String folder = values.getProperty(SECOND_FOLDER);
        try {
            return folder == null ? null : Path.of(folder);
        } catch (InvalidPathException e) {
            log.warn("Ignoring the second backup folder {}", folder, e);
            return null;
        }
    }

    synchronized Instant instant(String key) {
        String at = values.getProperty(key);
        try {
            return at == null ? null : Instant.parse(at);
        } catch (DateTimeException e) {
            log.warn("Ignoring {}={} in {}", key, at, file, e);
            return null;
        }
    }

    /**
     * Forgets what was known about the folder before.
     *
     * @throws IOException if it cannot be remembered; the folder before stays then
     */
    synchronized void useFolder(Path folder, Instant lastCopy) throws IOException {
        var before = new Properties();
        before.putAll(values);
        set(SECOND_FOLDER, folder);
        set(SECOND_LAST, lastCopy);
        set(SECOND_FAILING, null);
        try {
            write();
        } catch (IOException e) {
            values.clear();
            values.putAll(before);
            throw e;
        }
    }

    // The folder may have been changed while a slow drive was still being written.
    synchronized void secondReached(Path folder, Instant lastCopy) {
        if (folder.equals(folder())) {
            set(SECOND_LAST, lastCopy);
            store();
        }
    }

    synchronized void secondWorks(Path folder) {
        if (folder.equals(folder())) {
            works(SECOND_FAILING);
        }
    }

    synchronized void secondFails(Path folder, Instant now) {
        if (folder.equals(folder())) {
            fails(SECOND_FAILING, now);
        }
    }

    synchronized void works(String failingKey) {
        if (values.containsKey(failingKey)) {
            set(failingKey, null);
            store();
        }
    }

    /** Keeps the time of the first failure after a success. */
    synchronized void fails(String failingKey, Instant now) {
        if (!values.containsKey(failingKey)) {
            set(failingKey, now);
            store();
        }
    }

    private void set(String key, Object value) {
        if (value == null) {
            values.remove(key);
        } else {
            values.setProperty(key, value.toString());
        }
    }

    private void store() {
        try {
            write();
        } catch (IOException e) {
            log.warn("Cannot save the backup state to {}", file, e);
        }
    }

    private void write() throws IOException {
        if (file == null) {
            return;
        }
        Path target = file.toAbsolutePath();
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try (Writer out = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
            values.store(out, "Database copies");
        }
        // Replaced whole, so that a crash while writing cannot leave half a file.
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
