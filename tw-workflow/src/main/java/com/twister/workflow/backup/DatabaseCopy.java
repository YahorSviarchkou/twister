package com.twister.workflow.backup;

import java.nio.file.Path;
import java.time.Instant;

/** A copy of the database that can be restored. */
public record DatabaseCopy(Path file, Instant madeAt) {}
