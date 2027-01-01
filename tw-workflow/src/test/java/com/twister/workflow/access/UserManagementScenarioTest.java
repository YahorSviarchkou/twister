package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The owner hires, renames, re-roles and lets go of staff; the workshop always keeps an owner. */
class UserManagementScenarioTest {

    private static final Pin OWNER_PIN = new Pin("1357");

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private UserAccount owner;

    @BeforeEach
    void ownerSignsIn() {
        owner = workflow.person("Ivan", OWNER_PIN.digits(), Role.OWNER);
        workflow.signedInAs(owner);
    }

    @Test
    void ownerHiresAPersonWhoThenSignsIn() {
        UserId anna = workflow.createUser.handle(
                new CreateUser(" Anna ", Set.of(Role.FRONT_DESK, Role.MECHANIC), new Pin("2468")));

        assertThat(workflow.listUsers.handle(new ListUsers()))
                .containsExactly(
                        new UserSummary(
                                anna,
                                "Anna",
                                Set.of(Role.FRONT_DESK, Role.MECHANIC),
                                true,
                                true,
                                workflow.versionOf(anna)),
                        new UserSummary(
                                owner.id(), "Ivan", Set.of(Role.OWNER), true, true, workflow.versionOf(owner.id())));
        assertThat(workflow.signIn.handle(new SignIn(anna, new Pin("2468")))).isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void ownerRenamesAndReRolesAPerson() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));

        workflow.updateUser.handle(new UpdateUser(anna, workflow.versionOf(anna), "Anna K.", Set.of(Role.MECHANIC)));

        UserAccount stored = workflow.users.get(anna);
        assertThat(stored.displayName()).isEqualTo("Anna K.");
        assertThat(stored.roles()).containsExactly(Role.MECHANIC);
    }

    @Test
    void ownerResetsAForgottenPin() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));

        workflow.resetPin.handle(new ResetPin(anna, new Pin("1111")));

        assertThat(workflow.signIn.handle(new SignIn(anna, new Pin("1111")))).isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void aPersonWhoLeftCannotSignInUntilTheyReturn() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));

        workflow.deactivate.handle(new DeactivateUser(anna));

        assertThat(workflow.signIn.handle(new SignIn(anna, new Pin("2468")))).isEqualTo(new SignInResult.WrongPin());
        assertThat(workflow.listUsers.handle(new ListUsers()))
                .extracting(UserSummary::displayName)
                .containsExactly("Ivan", "Anna");

        workflow.reactivate.handle(new ReactivateUser(anna));

        assertThat(workflow.signIn.handle(new SignIn(anna, new Pin("2468")))).isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void activePeopleHaveDifferentNames() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));
        UserId oleg = workflow.createUser.handle(new CreateUser("Oleg", Set.of(Role.MECHANIC), new Pin("1111")));

        assertKey(
                "access.user.nameTaken",
                () -> workflow.createUser.handle(new CreateUser(" ANNA ", Set.of(Role.MECHANIC), new Pin("2222"))));
        assertKey(
                "access.user.nameTaken",
                () -> workflow.updateUser.handle(
                        new UpdateUser(oleg, workflow.versionOf(oleg), "anna", Set.of(Role.MECHANIC))));
        assertThat(workflow.users.all()).hasSize(3);

        // A name is free again once its holder has left, and the returning person must be told apart.
        workflow.deactivate.handle(new DeactivateUser(anna));
        UserId newAnna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.MECHANIC), new Pin("2222")));
        assertThat(newAnna).isNotEqualTo(anna);
        assertKey("access.user.nameTaken", () -> workflow.reactivate.handle(new ReactivateUser(anna)));
        assertThat(workflow.users.get(anna).active()).isFalse();
    }

    @Test
    void ownerCannotChangeTheirOwnRolesOrLeave() {
        assertKey(
                "access.self",
                () -> workflow.updateUser.handle(
                        new UpdateUser(owner.id(), workflow.versionOf(owner.id()), "Ivan", Set.of(Role.MECHANIC))));
        assertKey("access.self", () -> workflow.deactivate.handle(new DeactivateUser(owner.id())));

        // A new name is fine.
        workflow.updateUser.handle(
                new UpdateUser(owner.id(), workflow.versionOf(owner.id()), "Ivan P.", Set.of(Role.OWNER)));
        assertThat(workflow.users.get(owner.id()).displayName()).isEqualTo("Ivan P.");
        assertThat(workflow.users.get(owner.id()).isActiveOwner()).isTrue();
    }

    @Test
    void ownerCanLetAnotherOwnerGo() {
        UserId maria =
                workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));

        workflow.deactivate.handle(new DeactivateUser(maria, OWNER_PIN));

        assertThat(workflow.users.get(maria).active()).isFalse();
    }

    @Test
    void theLastActiveOwnerStaysEvenForASessionOlderThanTheChange() {
        UserId maria =
                workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));
        UserAccount mariaSignedIn = workflow.users.get(maria);
        // Ivan takes the owner role from Maria while she is still signed in with it.
        workflow.updateUser.handle(
                new UpdateUser(maria, workflow.versionOf(maria), "Maria", Set.of(Role.FRONT_DESK), OWNER_PIN));
        workflow.session.actor = mariaSignedIn.toActor();

        assertKey(
                "access.lastOwner", () -> workflow.deactivate.handle(new DeactivateUser(owner.id(), new Pin("2468"))));
        assertThat(workflow.users.get(owner.id()).isActiveOwner()).isTrue();
    }

    @Test
    void onlyOwnersManageTheStaff() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));
        workflow.signedInAs(workflow.users.get(anna));

        assertKey("access.denied", () -> workflow.listUsers.handle(new ListUsers()));
        assertKey(
                "access.denied",
                () -> workflow.createUser.handle(new CreateUser("Oleg", Set.of(Role.MECHANIC), new Pin("1111"))));
        assertKey(
                "access.denied",
                () -> workflow.updateUser.handle(
                        new UpdateUser(anna, workflow.versionOf(anna), "Anna", Set.of(Role.OWNER))));
        assertKey("access.denied", () -> workflow.resetPin.handle(new ResetPin(owner.id(), new Pin("0000"))));
        assertKey("access.denied", () -> workflow.deactivate.handle(new DeactivateUser(owner.id())));
        assertKey("access.denied", () -> workflow.reactivate.handle(new ReactivateUser(owner.id())));
        assertThat(workflow.users.all()).extracting(UserAccount::version).containsOnly(1L);
    }

    @Test
    void whatConcernsAnOwnerNeedsThePinOfTheOwnerWhoDoesIt() {
        UserId maria =
                workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));
        long events = workflow.accessEvents.lastSeq();
        Map<String, Consumer<Pin>> changes = Map.of(
                "hire",
                pin -> workflow.createUser.handle(new CreateUser("Oleg", Set.of(Role.OWNER), new Pin("1111"), pin)),
                "promote",
                pin -> workflow.updateUser.handle(
                        new UpdateUser(anna, workflow.versionOf(anna), "Anna", Set.of(Role.OWNER), pin)),
                "demote",
                pin -> workflow.updateUser.handle(
                        new UpdateUser(maria, workflow.versionOf(maria), "Maria", Set.of(Role.MECHANIC), pin)),
                "reset",
                pin -> workflow.resetPin.handle(new ResetPin(maria, new Pin("1111"), pin)),
                "let go",
                pin -> workflow.deactivate.handle(new DeactivateUser(maria, pin)));

        changes.forEach((name, change) -> {
            assertKey("access.ownerPin.required", () -> change.accept(null));
            // Maria's PIN does not count: it is Ivan who is signed in.
            assertKey("access.ownerPin.wrong", () -> change.accept(new Pin("2468")));
            workflow.attempts.succeeded(owner.id());
        });

        assertThat(workflow.accessEvents.lastSeq()).isEqualTo(events);
        assertThat(workflow.users.all()).hasSize(3);
        assertThat(workflow.users.get(maria).isActiveOwner()).isTrue();
        assertThat(workflow.users.get(anna).roles()).containsExactly(Role.FRONT_DESK);

        workflow.deactivate.handle(new DeactivateUser(maria, OWNER_PIN));
        assertKey("access.ownerPin.required", () -> workflow.reactivate.handle(new ReactivateUser(maria)));
        workflow.reactivate.handle(new ReactivateUser(maria, OWNER_PIN));
        assertThat(workflow.users.get(maria).isActiveOwner()).isTrue();
    }

    @Test
    void anOwnerKeepsOtherRolesAndTheirNameWithoutThePin() {
        UserId maria =
                workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));

        workflow.updateUser.handle(
                new UpdateUser(maria, workflow.versionOf(maria), "Maria K.", Set.of(Role.OWNER, Role.MECHANIC)));

        assertThat(workflow.users.get(maria).roles()).containsExactlyInAnyOrder(Role.OWNER, Role.MECHANIC);
    }

    @Test
    void wrongOwnerPinsLockAsAtTheSignIn() {
        UserId maria =
                workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));
        for (int attempt = 1; attempt < SignInAttempts.MAX_FAILURES; attempt++) {
            assertKey(
                    "access.ownerPin.wrong",
                    () -> workflow.deactivate.handle(new DeactivateUser(maria, new Pin("0000"))));
        }
        assertKey("access.pin.locked", () -> workflow.deactivate.handle(new DeactivateUser(maria, new Pin("0000"))));

        assertKey("access.pin.locked", () -> workflow.deactivate.handle(new DeactivateUser(maria, OWNER_PIN)));
        assertThat(workflow.signIn.handle(new SignIn(owner.id(), OWNER_PIN))).isInstanceOf(SignInResult.Locked.class);

        workflow.clock.advance(SignInAttempts.LOCK);
        workflow.deactivate.handle(new DeactivateUser(maria, OWNER_PIN));
        assertThat(workflow.users.get(maria).active()).isFalse();
    }

    @Test
    void aChangeTheStaffRulesRefuseCountsNoWrongPin() {
        workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468"), OWNER_PIN));
        var taken = new CreateUser("maria", Set.of(Role.OWNER), new Pin("2468"), new Pin("0000"));

        for (int attempt = 0; attempt < SignInAttempts.MAX_FAILURES; attempt++) {
            assertKey("access.user.nameTaken", () -> workflow.createUser.handle(taken));
        }

        assertThat(workflow.attempts.lockedUntil(owner.id())).isEmpty();
    }

    @Test
    void wrongCurrentPinsLockAsAtTheSignIn() {
        for (int attempt = 1; attempt < SignInAttempts.MAX_FAILURES; attempt++) {
            assertKey(
                    "access.pin.current.wrong",
                    () -> workflow.changeOwnPin.handle(new ChangeOwnPin(new Pin("0000"), new Pin("1111"))));
        }
        assertKey(
                "access.pin.locked",
                () -> workflow.changeOwnPin.handle(new ChangeOwnPin(new Pin("0000"), new Pin("1111"))));
        assertKey(
                "access.pin.locked", () -> workflow.changeOwnPin.handle(new ChangeOwnPin(OWNER_PIN, new Pin("1111"))));

        workflow.clock.advance(SignInAttempts.LOCK);
        workflow.changeOwnPin.handle(new ChangeOwnPin(OWNER_PIN, new Pin("1111")));
        assertThat(workflow.signIn.handle(new SignIn(owner.id(), new Pin("1111"))))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void everyChangeOfAnAccountIsRecordedWithWhoDidIt() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));
        workflow.updateUser.handle(new UpdateUser(anna, workflow.versionOf(anna), "Anna K.", Set.of(Role.FRONT_DESK)));
        workflow.updateUser.handle(new UpdateUser(anna, workflow.versionOf(anna), "Anna K.", Set.of(Role.MECHANIC)));
        workflow.resetPin.handle(new ResetPin(anna, new Pin("1111")));
        workflow.deactivate.handle(new DeactivateUser(anna));
        workflow.deactivate.handle(new DeactivateUser(anna));
        workflow.reactivate.handle(new ReactivateUser(anna));

        assertThat(workflow.accessEvents.after(0))
                .allSatisfy(event -> {
                    assertThat(event.subject()).isEqualTo(anna);
                    assertThat(event.actor()).isEqualTo(owner.id());
                })
                .extracting(AccessEvent::kind, event -> event.rolesChange().orElse(null))
                .containsExactly(
                        tuple(
                                AccessEventKind.USER_CREATED,
                                new AccessEvent.RolesChange(Set.of(), Set.of(Role.FRONT_DESK))),
                        tuple(
                                AccessEventKind.USER_ROLES_CHANGED,
                                new AccessEvent.RolesChange(Set.of(Role.FRONT_DESK), Set.of(Role.MECHANIC))),
                        tuple(AccessEventKind.USER_PIN_RESET, null),
                        tuple(AccessEventKind.USER_DEACTIVATED, null),
                        tuple(AccessEventKind.USER_REACTIVATED, null));
    }

    @Test
    void changingSomeoneUnknownFails() {
        assertKey("user.notFound", () -> workflow.deactivate.handle(new DeactivateUser(UserId.newId())));
    }

    private static void assertKey(String key, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo(key));
    }

    // The command carries every role, so a list read before another change would quietly take that change back.
    @Test
    void anEditFromAnOutdatedListChangesNothing() {
        UserId oleg = workflow.person("Oleg", "1111", Role.FRONT_DESK).id();
        long shown = workflow.versionOf(oleg);
        workflow.updateUser.handle(new UpdateUser(oleg, shown, "Oleg", Set.of(Role.MECHANIC)));
        long events = workflow.accessEvents.lastSeq();

        assertKey(
                "user.stale",
                () -> workflow.updateUser.handle(new UpdateUser(oleg, shown, "Oleg K.", Set.of(Role.FRONT_DESK))));

        assertThat(workflow.users.get(oleg).roles()).containsExactly(Role.MECHANIC);
        assertThat(workflow.users.get(oleg).displayName()).isEqualTo("Oleg");
        assertThat(workflow.accessEvents.lastSeq()).isEqualTo(events);
    }
}
