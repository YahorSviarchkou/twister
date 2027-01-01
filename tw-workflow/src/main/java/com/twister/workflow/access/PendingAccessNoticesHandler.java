package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class PendingAccessNoticesHandler {

    private final CurrentActor currentActor;
    private final UserAccounts users;
    private final AccessEvents events;

    PendingAccessNoticesHandler(CurrentActor currentActor, UserAccounts users, AccessEvents events) {
        this.currentActor = currentActor;
        this.users = users;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AccessNotice> handle(PendingAccessNotices query) {
        Actor actor = currentActor.current();
        if (!actor.has(Role.OWNER)
                || users.find(actor.userId()).filter(UserAccount::isActiveOwner).isEmpty()) {
            return List.of();
        }
        return events.seenUpTo(actor.userId()).map(events::after).orElseGet(List::of).stream()
                // Whoever did it knows; the owner it was done to has to hear of it.
                .filter(event -> !event.actor().equals(actor.userId()))
                .filter(event -> event.kind() == AccessEventKind.RECOVERED_WITH_CODE
                        || event.kind() == AccessEventKind.OWNER_PIN_RESET)
                .map(event -> new AccessNotice(
                        event.seq(),
                        event.kind(),
                        users.get(event.subject()).displayName(),
                        users.get(event.actor()).displayName(),
                        event.at(),
                        event.subject().equals(actor.userId())))
                .toList();
    }
}
