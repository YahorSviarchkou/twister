package com.twister.workflow.backup;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.util.List;

@UseCase
public class ListDatabaseCopiesHandler {

    private final DatabaseRestores restores;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ListDatabaseCopiesHandler(DatabaseRestores restores, CurrentActor actor, AccessPolicy access) {
        this.restores = restores;
        this.actor = actor;
        this.access = access;
    }

    /** @return the newest first */
    public List<DatabaseCopy> handle(ListDatabaseCopies query) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        return restores.copies();
    }
}
