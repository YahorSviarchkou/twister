package com.twister.persistence.shared.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies the database with {@code VACUUM INTO}: a consistent, compact snapshot taken while the app keeps running
 * (tw-docs/adr/0009). A failed copy is logged and never stops the app; the data itself is untouched by it.
 */
public class SqliteBackup {

    private static final Logger log = LoggerFactory.getLogger(SqliteBackup.class);

    // No ':' (not allowed in Windows file names); the names sort by time.
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS");
    private static final String PREFIX = "twister-";
    private static final String SUFFIX = ".db";

    private final DataSource dataSource;
    private final Clock clock;
    private final BackupProperties properties;

    public SqliteBackup(DataSource dataSource, Clock clock, BackupProperties properties) {
        this.dataSource = dataSource;
        this.clock = clock;
        this.properties = properties;
    }

    /**
     * Writes a copy and deletes the oldest ones beyond {@link BackupProperties#keep()}. An empty database, such as a new
     * installation before its first migration, is not copied.
     *
     * @param reason a short word in the file name, for example {@code startup}
     * @return the copy, or empty if there was nothing to copy or the copy failed
     */
    public Optional<Path> create(String reason) {
        try {
            Path directory = Files.createDirectories(properties.directory());
            Path target = directory.resolve(
                    PREFIX + STAMP.format(clock.instant().atZone(clock.getZone())) + "-" + reason + SUFFIX);
            if (!copyInto(target)) {
                return Optional.empty();
            }
            deleteOldCopies(directory);
            log.info("Database copied to {}", target);
            return Optional.of(target);
        } catch (IOException | SQLException | RuntimeException e) {
            log.warn("Could not copy the database to {}", properties.directory(), e);
            return Optional.empty();
        }
    }

    /** {@code VACUUM INTO} fails inside a transaction, so it gets its own connection in auto-commit mode. */
    private boolean copyInto(Path target) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(true);
            try (var count = connection.createStatement();
                    var rows = count.executeQuery("SELECT count(*) FROM sqlite_schema")) {
                if (!rows.next() || rows.getInt(1) == 0) {
                    return false;
                }
            }
            // A bound parameter, so quotes and letters outside ASCII in the path need no escaping.
            try (var vacuum = connection.prepareStatement("VACUUM INTO ?")) {
                vacuum.setString(1, target.toString());
                vacuum.execute();
            }
            return true;
        }
    }

    private void deleteOldCopies(Path directory) throws IOException {
        List<Path> copies;
        try (Stream<Path> files = Files.list(directory)) {
            copies = files.filter(SqliteBackup::isCopy)
                    .sorted(Comparator.comparing(
                                    (Path file) -> file.getFileName().toString())
                            .reversed())
                    .toList();
        }
        for (Path old : copies.subList(Math.min(properties.keep(), copies.size()), copies.size())) {
            Files.deleteIfExists(old);
        }
    }

    private static boolean isCopy(Path file) {
        String name = file.getFileName().toString();
        return Files.isRegularFile(file) && name.startsWith(PREFIX) && name.endsWith(SUFFIX);
    }
}
