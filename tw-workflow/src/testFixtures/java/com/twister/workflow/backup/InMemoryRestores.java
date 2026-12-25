package com.twister.workflow.backup;

import com.twister.domain.shared.DomainException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Remembers which copy would be restored; files in {@link #damaged} are refused. */
public class InMemoryRestores implements DatabaseRestores {

    public final List<DatabaseCopy> copies = new ArrayList<>();
    public final Set<Path> damaged = new HashSet<>();

    /** What the next start would restore, {@code null} for nothing. */
    public Path prepared;

    @Override
    public List<DatabaseCopy> copies() {
        return List.copyOf(copies);
    }

    @Override
    public void prepare(Path file) {
        if (damaged.contains(file)) {
            throw new DomainException("backup.restore.damaged");
        }
        prepared = file;
    }
}
