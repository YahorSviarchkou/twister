package com.twister.workflow.backup;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * How the assembly deals with a database that cannot be opened, while the application starts and before anything is
 * created in its place. The persistence adapter asks and then does what was chosen.
 */
public interface StartupRestore {

    enum Problem {
        /** There is no database, although there are copies or other traces of one. */
        MISSING,
        /** The file is there, but it is not a readable database. */
        DAMAGED
    }

    /**
     * Asks what to do. Throws to stop the start and leave everything as it is.
     *
     * @param copies what can be restored, the newest first; may be empty
     * @param refusedKey the message key of why the last answer did not work, {@code null} the first time
     * @return the copy to restore; empty to start with a new, empty database
     */
    Optional<Path> choose(Problem problem, List<DatabaseCopy> copies, String refusedKey);

    /** The exception that stops the start when a prepared copy could not be put in place; the old database stays. */
    RuntimeException failed(Exception cause);
}
