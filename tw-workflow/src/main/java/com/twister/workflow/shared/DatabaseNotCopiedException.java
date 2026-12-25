package com.twister.workflow.shared;

import java.nio.file.Path;

/**
 * The database has to be migrated, but no checked copy of it could be made first (tw-docs/adr/0009). Thrown by the
 * persistence adapter while the application starts, before the migration; the database is as it was.
 */
public class DatabaseNotCopiedException extends RuntimeException {

    private final Path directory;

    /** @param directory where the copy should have gone */
    public DatabaseNotCopiedException(Path directory, Throwable cause) {
        super("The database was not migrated, as it could not be copied to " + directory, cause);
        this.directory = directory;
    }

    public Path directory() {
        return directory;
    }
}
