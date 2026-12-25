package com.twister.persistence.shared.backup;

import java.nio.file.Path;

/** How an attempt to copy the database ended. */
public sealed interface BackupResult {

    /** @param file the finished copy, checked and under its final name */
    record Copied(Path file) implements BackupResult {}

    /** The database has no tables yet, as in a new installation before its first migration. */
    record NothingToCopy() implements BackupResult {}

    /** Nothing is left of the attempt; the database is untouched. */
    record Failed(Exception cause) implements BackupResult {}
}
