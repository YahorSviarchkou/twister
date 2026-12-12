package com.twister.domain.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Optional;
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
    void staffCanSetTheirFirstPinAndThenBecomeAnOwner() {
        var account = UserAccount.createWithoutPin(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        assertFalse(UserAccount.restore(account.snapshot()).hasPin());
        assertKey("access.owner.pinRequired", () -> account.update("Anna K.", Set.of(Role.OWNER)));
        assertEquals("Anna", account.displayName());
        assertEquals(Set.of(Role.FRONT_DESK), account.roles());

        var pin = new PinHash("{noop}5678");
        account.setPin(pin);
        account.update("Anna K.", Set.of(Role.OWNER));
        account.deactivate();
        account.reactivate();

        assertKey("access.pin.alreadySet", () -> account.setPin(HASH));
        assertEquals(pin, account.pinHash());
        assertTrue(account.hasPin());
        assertTrue(account.isActiveOwner());
    }

    @Test
    void anOwnerMustHaveAPinEvenWhileInactive() {
        var id = UserId.newId();
        var roles = Set.of(Role.OWNER);
        assertKey("access.owner.pinRequired", () -> UserAccount.createWithoutPin(id, "Anna", roles, HASH));

        var stored = new UserAccount.Snapshot(id, "Anna", roles, HASH, false, false, 1, Optional.empty(), false);
        assertKey("access.owner.pinRequired", () -> UserAccount.restore(stored));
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
                stored.id(),
                stored.displayName(),
                stored.roles(),
                stored.pinHash(),
                stored.hasPin(),
                stored.active(),
                3,
                stored.recoveryCode(),
                stored.recoveryCodeSaved());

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

    @Test
    void onlyAnActiveOwnerCanIssueACodeAndOnlyAnExistingCodeCanBeConfirmed() {
        var owner = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.OWNER), HASH);
        var staff = UserAccount.create(UserId.newId(), "Oleg", Set.of(Role.MECHANIC), HASH);
        var codeHash = new RecoveryCodeHash("{fake}2345ABCD");

        assertKey("access.recovery.none", owner::confirmRecoveryCodeSaved);
        assertKey("access.recovery.notOwner", () -> staff.issueRecoveryCode(codeHash));
        owner.deactivate();
        assertKey("access.recovery.notOwner", () -> owner.issueRecoveryCode(codeHash));
    }

    @Test
    void pinChangeAndOwnerEditsKeepTheCodeAndItsConfirmation() {
        var owner = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.OWNER), HASH);
        var codeHash = new RecoveryCodeHash("{fake}2345ABCD");
        owner.issueRecoveryCode(codeHash);
        assertFalse(owner.hasSavedRecoveryCode());
        owner.confirmRecoveryCodeSaved();

        owner.changePin(new PinHash("{noop}5678"));
        owner.update("Anna K.", Set.of(Role.OWNER, Role.MECHANIC));

        var restored = UserAccount.restore(owner.snapshot());
        assertEquals(Optional.of(codeHash), restored.recoveryCode());
        assertTrue(restored.hasSavedRecoveryCode());
    }

    @Test
    void replacementClearsConfirmationAndDemotionOrDeactivationDropsTheCode() {
        var owner = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.OWNER), HASH);
        var codeHash = new RecoveryCodeHash("{fake}2345ABCD");
        var replacement = new RecoveryCodeHash("{fake}6789ABCD");
        owner.issueRecoveryCode(codeHash);
        owner.confirmRecoveryCodeSaved();

        owner.issueRecoveryCode(replacement);
        assertEquals(Optional.of(replacement), owner.recoveryCode());
        assertFalse(owner.hasSavedRecoveryCode());

        owner.confirmRecoveryCodeSaved();
        owner.update("Anna", Set.of(Role.MECHANIC));
        assertTrue(owner.recoveryCode().isEmpty());
        assertFalse(owner.hasSavedRecoveryCode());

        owner.update("Anna", Set.of(Role.OWNER));
        owner.issueRecoveryCode(codeHash);
        owner.confirmRecoveryCodeSaved();
        owner.deactivate();
        owner.reactivate();
        assertTrue(owner.recoveryCode().isEmpty());
        assertFalse(owner.hasSavedRecoveryCode());
    }

    @Test
    void restoreRejectsInvalidRecoveryState() {
        var id = UserId.newId();
        var savedWithoutCode =
                new UserAccount.Snapshot(id, "Anna", Set.of(Role.OWNER), HASH, true, true, 1, Optional.empty(), true);
        var staffWithCode = new UserAccount.Snapshot(
                id,
                "Anna",
                Set.of(Role.MECHANIC),
                HASH,
                true,
                true,
                1,
                Optional.of(new RecoveryCodeHash("{fake}2345ABCD")),
                false);

        assertKey("access.recovery.none", () -> UserAccount.restore(savedWithoutCode));
        assertKey("access.recovery.notOwner", () -> UserAccount.restore(staffWithCode));
    }

    private static void assertKey(String key, Runnable action) {
        var error = assertThrows(DomainException.class, action::run);
        assertEquals(key, error.messageKey());
    }
}
