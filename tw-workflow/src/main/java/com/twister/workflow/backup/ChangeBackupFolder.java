package com.twister.workflow.backup;

import java.nio.file.Path;

/** @param folder where copies go in addition, {@code null} for nowhere */
public record ChangeBackupFolder(Path folder) {}
