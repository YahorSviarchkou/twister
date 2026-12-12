package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.NotActiveOwnerException;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AcknowledgeAccessNoticesHandler {

    private final CurrentActor currentActor;
    private final UserAccounts users;
    private final AccessEvents events;

    AcknowledgeAccessNoticesHandler(CurrentActor currentActor, UserAccounts users, AccessEvents events) {
        this.currentActor = currentActor;
        this.users = users;
        this.events = events;
    }

    public void handle(AcknowledgeAccessNotices command) {
        Actor actor = currentActor.current();
        if (!actor.userId().equals(command.owner())) {
            throw new NotSignedInException();
        }
        if (!actor.has(Role.OWNER)
                || users.find(actor.userId()).filter(UserAccount::isActiveOwner).isEmpty()) {
            throw new NotActiveOwnerException();
        }
        events.markSeen(actor.userId(), command.upTo());
    }
}
