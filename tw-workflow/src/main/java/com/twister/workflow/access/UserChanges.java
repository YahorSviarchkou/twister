package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * The steps every staff management use case shares: only someone with {@link Permission#USERS_MANAGE} may do it, and
 * after the change the names of active people stay unique and at least one active owner remains.
 */
class UserChanges {

    private final UserAccounts users;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final AccessEvents events;
    private final Clock clock;

    UserChanges(UserAccounts users, CurrentActor actor, AccessPolicy access, AccessEvents events, Clock clock) {
        this.users = users;
        this.actor = actor;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    /** The signed-in manager of the staff. */
    Actor manager() {
        Actor manager = actor.current();
        access.require(manager, Permission.USERS_MANAGE);
        return manager;
    }

    /** Loads the account, lets the change act on it for the manager, checks the staff rules and saves it. */
    void change(UserId id, Change change) {
        Actor manager = manager();
        UserAccount account = users.get(id);
        boolean wasActiveOwner = account.isActiveOwner();
        change.apply(manager, account);
        save(account, wasActiveOwner);
    }

    /**
     * Saves a new or changed account if the staff rules still hold with it.
     *
     * @throws DomainException {@code access.user.nameTaken} or {@code access.lastOwner}
     */
    void save(UserAccount account, boolean wasActiveOwner) {
        List<UserAccount> others = new ArrayList<>(users.all());
        others.removeIf(other -> other.id().equals(account.id()));
        // Only active people need names to tell them apart at the sign-in screen.
        if (account.active()
                && others.stream()
                        .filter(UserAccount::active)
                        .anyMatch(other -> other.displayName().equalsIgnoreCase(account.displayName()))) {
            throw new DomainException("access.user.nameTaken");
        }
        // The manager cannot act on their own roles or activity, but a session can be older than a change by
        // another owner, so the rule is checked against the stored accounts.
        if (!account.isActiveOwner() && others.stream().noneMatch(UserAccount::isActiveOwner)) {
            throw new DomainException("access.lastOwner");
        }
        users.save(account);
        if (!wasActiveOwner && account.isActiveOwner()) {
            events.markSeen(account.id(), clock.instant());
        }
    }

    /** Stops an owner from changing their own roles or activity, which could lock everybody out. */
    static void requireNotSelf(Actor manager, UserAccount account) {
        if (manager.userId().equals(account.id())) {
            throw new DomainException("access.self");
        }
    }

    @FunctionalInterface
    interface Change {
        void apply(Actor manager, UserAccount account);
    }
}
