package com.twister.workflow.workshop;

import com.twister.domain.workshop.Workshop;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowWorkshopHandler {

    private final WorkshopSettings settings;
    private final CurrentActor actor;

    ShowWorkshopHandler(WorkshopSettings settings, CurrentActor actor) {
        this.settings = settings;
        this.actor = actor;
    }

    /**
     * @return the stored workshop, or {@link Workshop#notSetUp()} before the owner saved it
     * @throws com.twister.workflow.access.NotSignedInException if nobody is signed in
     */
    @Transactional(readOnly = true)
    public Workshop handle(ShowWorkshop query) {
        // Every role may read it, but only someone signed in: no permission, only the actor.
        actor.current();
        return settings.load();
    }
}
