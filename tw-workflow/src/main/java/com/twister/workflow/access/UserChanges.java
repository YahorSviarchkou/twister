package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.NotActiveOwnerException;
import com.twister.domain.access.Permission;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The steps every staff management use case shares: only someone with {@link Permission#USERS_MANAGE} may do it, a
 * change that concerns an owner is confirmed with the PIN of the owner who makes it, and after the change the names
 * of active people stay unique and at least one active owner remains. What changed is recorded with it.
 */
class UserChanges {

    private final UserAccounts users;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final AccessEvents events;
    private final PinHasher pins;
    private final SignInAttempts attempts;
    private final Clock clock;

    UserChanges(
            UserAccounts users,
            CurrentActor actor,
            AccessPolicy access,
            AccessEvents events,
            PinHasher pins,
            SignInAttempts attempts,
            Clock clock) {
        this.users = users;
        this.actor = actor;
        this.access = access;
        this.events = events;
        this.pins = pins;
        this.attempts = attempts;
        this.clock = clock;
    }

    /** The signed-in manager of the staff. */
    Actor manager() {
        Actor manager = actor.current();
        access.require(manager, Permission.USERS_MANAGE);
        return manager;
    }

    /**
     * Checks the PIN of the owner who changes another owner or makes somebody one. Wrong PINs count against the same
     * lock as at the sign-in, so a change the staff rules refuse anyway is refused before the PIN is looked at.
     *
     * @param account the account as it will be saved
     * @throws DomainException {@code access.user.nameTaken}, {@code access.lastOwner}, {@code access.ownerPin.required}, {@code access.ownerPin.wrong} or
     *     {@code access.pin.locked}
     * @throws NotActiveOwnerException if the session is older than a change that took the owner role away
     */
    void confirmAsOwner(Actor manager, Pin pin, UserAccount account) {
        requireStaffRules(account);
        if (pin == null) {
            throw new DomainException("access.ownerPin.required");
        }
        attempts.serialized(manager.userId(), () -> {
            UserAccount owner = users.find(manager.userId())
                    .filter(UserAccount::isActiveOwner)
                    .orElseThrow(NotActiveOwnerException::new);
            attempts.require(owner.id(), pins.matches(pin, owner.pinHash()), "access.ownerPin.wrong");
            return null;
        });
    }

    /** Loads the account, lets the change act on it for the manager, checks the staff rules and saves it. */
    void change(UserId id, Change change) {
        Actor manager = manager();
        UserAccount account = users.get(id);
        boolean wasActiveOwner = account.isActiveOwner();
        Optional<AccessEvent> event = change.apply(manager, account);
        save(account, wasActiveOwner, event);
    }

    /**
     * Saves a new or changed account if the staff rules still hold with it, and records what happened.
     *
     * @throws DomainException {@code access.user.nameTaken} or {@code access.lastOwner}
     */
    void save(UserAccount account, boolean wasActiveOwner, Optional<AccessEvent> event) {
        requireStaffRules(account);
        users.save(account);
        event.ifPresent(events::record);
        if (!wasActiveOwner && account.isActiveOwner()) {
            events.markSeen(account.id(), newsStartsAfter(account.id()));
        }
    }

    /**
     * A new or returning owner does not read what happened among the others before, except that somebody reset their own
     * PIN while they were away.
     */
    private long newsStartsAfter(UserId owner) {
        long seen = events.seenUpTo(owner).orElse(0L);
        return events.latest(owner, AccessEventKind.OWNER_PIN_RESET)
                .filter(reset -> reset.seq() > seen)
                .map(reset -> reset.seq() - 1)
                .orElseGet(events::lastSeq);
    }

    private void requireStaffRules(UserAccount account) {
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
    }

    AccessEvent event(AccessEventKind kind, UserAccount account, Actor manager) {
        return new AccessEvent(kind, account.id(), manager.userId(), clock.instant());
    }

    AccessEvent rolesEvent(AccessEventKind kind, UserAccount account, Set<Role> before, Actor manager) {
        return AccessEvent.rolesChanged(kind, account.id(), manager.userId(), clock.instant(), before, account.roles());
    }

    /**
     * Stops an owner from changing their own roles or activity, which could lock everybody out, or resetting their own
     * PIN, which would also drop their recovery code.
     */
    static void requireNotSelf(Actor manager, UserAccount account) {
        if (manager.userId().equals(account.id())) {
            throw new DomainException("access.self");
        }
    }

    @FunctionalInterface
    interface Change {
        /** @return what to record, empty if nothing about the access changed */
        Optional<AccessEvent> apply(Actor manager, UserAccount account);
    }
}
