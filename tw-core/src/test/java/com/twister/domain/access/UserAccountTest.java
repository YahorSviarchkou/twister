package com.twister.domain.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UserAccountTest {

    private static final PinHash HASH = new PinHash("{noop}1234");

    @Test
    void newAccountIsActiveWithATrimmedName() {
        var account = UserAccount.create(UserId.newId(), "  Anna  ", Set.of(Role.FRONT_DESK), HASH);

        assertEquals("Anna", account.displayName());
        assertTrue(account.active());
        assertEquals(0, account.version());
    }

    @Test
    void needsANameAndARole() {
        assertKey("access.user.name.missing", () -> UserAccount.create(UserId.newId(), " ", Set.of(Role.OWNER), HASH));
        assertKey("access.user.name.missing", () -> UserAccount.create(UserId.newId(), null, Set.of(Role.OWNER), HASH));
        assertKey("access.user.roles.empty", () -> UserAccount.create(UserId.newId(), "Anna", Set.of(), HASH));
        assertKey("access.user.roles.empty", () -> UserAccount.create(UserId.newId(), "Anna", null, HASH));
    }

    @Test
    void failedUpdateChangesNothing() {
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);

        assertKey("access.user.roles.empty", () -> account.update("Maria", Set.of()));

        assertEquals("Anna", account.displayName());
        assertEquals(Set.of(Role.FRONT_DESK), account.roles());
    }

    @Test
    void updateReplacesNameAndRoles() {
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);

        account.update(" Anna K. ", Set.of(Role.FRONT_DESK, Role.MECHANIC));

        assertEquals("Anna K.", account.displayName());
        assertEquals(Set.of(Role.FRONT_DESK, Role.MECHANIC), account.roles());
    }

    @Test
    void onlyAnActiveOwnerCountsAsOwner() {
        var owner = UserAccount.create(UserId.newId(), "Ivan", Set.of(Role.OWNER, Role.MECHANIC), HASH);
        var mechanic = UserAccount.create(UserId.newId(), "Oleg", Set.of(Role.MECHANIC), HASH);

        assertTrue(owner.isActiveOwner());
        assertFalse(mechanic.isActiveOwner());

        owner.deactivate();
        assertFalse(owner.isActiveOwner());

        owner.reactivate();
        assertTrue(owner.isActiveOwner());
    }

    @Test
    void actsWithItsCurrentNameAndRoles() {
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        account.update("Anna", Set.of(Role.FRONT_DESK, Role.MECHANIC));

        Actor actor = account.toActor();

        assertEquals(account.id(), actor.userId());
        assertEquals("Anna", actor.displayName());
        assertTrue(actor.has(Role.MECHANIC));
        assertFalse(actor.has(Role.OWNER));
    }

    @Test
    void snapshotRestoresTheSameAccount() {
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        account.changePin(new PinHash("{noop}5678"));
        account.deactivate();
        var stored = account.snapshot();
        var loaded = new UserAccount.Snapshot(
                stored.id(), stored.displayName(), stored.roles(), stored.pinHash(), stored.active(), 3);

        var restored = UserAccount.restore(loaded);

        assertEquals(loaded, restored.snapshot());
        assertEquals(new PinHash("{noop}5678"), restored.pinHash());
        assertFalse(restored.active());
        assertEquals(3, restored.version());
    }

    @Test
    void rolesCannotBeChangedFromOutside() {
        Set<Role> roles = new HashSet<>(Set.of(Role.FRONT_DESK));
        var account = UserAccount.create(UserId.newId(), "Anna", roles, HASH);

        roles.add(Role.OWNER);

        assertEquals(EnumSet.of(Role.FRONT_DESK), account.roles());
        assertThrows(UnsupportedOperationException.class, () -> account.roles().add(Role.OWNER));
    }

    private static void assertKey(String key, Runnable action) {
        var error = assertThrows(DomainException.class, action::run);
        assertEquals(key, error.messageKey());
    }
}
