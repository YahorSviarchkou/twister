package com.twister.workflow.backup;

import java.nio.file.Path;

/** @param file the copy that replaces the database at the next start */
public record PrepareRestore(Path file) {}
