package com.twister.workflow.workshop;

import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.shared.CurrentActor;

/** The workshop use cases wired by hand over an in-memory port, acting for the given session. */
public class WorkshopTestWorkflow {

    public final InMemoryWorkshopSettings settings = new InMemoryWorkshopSettings();

    public final ShowWorkshopHandler show;
    public final ChangeWorkshopHandler change;

    public WorkshopTestWorkflow(CurrentActor session) {
        show = new ShowWorkshopHandler(settings, session);
        change = new ChangeWorkshopHandler(settings, session, new RolePermissions());
    }
}
