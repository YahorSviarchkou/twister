package com.twister.workflow.backup;

import java.nio.file.Path;
import java.util.List;

/** Going back to a copy of the database (tw-docs/adr/0009). An open database cannot be replaced, the next start can. */
public interface DatabaseRestores {

    /** The copies in both folders, the newest first; without the second folder while it is not there. */
    List<DatabaseCopy> copies();

    /**
     * Checks a copy and prepares it, so that the next start puts it in the place of the database. From then on the
     * file itself is not needed.
     *
     * @param file one of the {@link #copies()} or a database from elsewhere, such as another PC
     * @throws com.twister.domain.shared.DomainException {@code backup.restore.*} if it cannot be restored; nothing is
     *     changed then
     */
    void prepare(Path file);
}
