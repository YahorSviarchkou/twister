package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The owner hires, renames, re-roles and lets go of staff; the workshop always keeps an owner. */
class UserManagementScenarioTest {

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private UserAccount owner;

    @BeforeEach
    void ownerSignsIn() {
        owner = workflow.person("Ivan", "1357", Role.OWNER);
        workflow.signedInAs(owner);
    }

    @Test
    void ownerHiresAPersonWhoThenSignsIn() {
        UserId anna = workflow.createUser.handle(
                new CreateUser(" Anna ", Set.of(Role.FRONT_DESK, Role.MECHANIC), new Pin("2468")));

        assertThat(workflow.listUsers.handle(new ListUsers()))
                .containsExactly(
                        new UserSummary(anna, "Anna", Set.of(Role.FRONT_DESK, Role.MECHANIC), true),
                        new UserSummary(owner.id(), "Ivan", Set.of(Role.OWNER), true));
        assertThat(workflow.signIn.handle(new SignIn(anna, new Pin("2468")))).isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void ownerRenamesAndReRolesAPerson() {
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), new Pin("2468")));

        workflow.updateUser.handle(new UpdateUser(anna, "Anna K.", Set.of(Role.MECHANIC)));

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
                () -> workflow.updateUser.handle(new UpdateUser(oleg, "anna", Set.of(Role.MECHANIC))));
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
                () -> workflow.updateUser.handle(new UpdateUser(owner.id(), "Ivan", Set.of(Role.MECHANIC))));
        assertKey("access.self", () -> workflow.deactivate.handle(new DeactivateUser(owner.id())));

        // A new name is fine.
        workflow.updateUser.handle(new UpdateUser(owner.id(), "Ivan P.", Set.of(Role.OWNER)));
        assertThat(workflow.users.get(owner.id()).displayName()).isEqualTo("Ivan P.");
        assertThat(workflow.users.get(owner.id()).isActiveOwner()).isTrue();
    }

    @Test
    void ownerCanLetAnotherOwnerGo() {
        UserId maria = workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468")));

        workflow.deactivate.handle(new DeactivateUser(maria));

        assertThat(workflow.users.get(maria).active()).isFalse();
    }

    @Test
    void theLastActiveOwnerStaysEvenForASessionOlderThanTheChange() {
        UserId maria = workflow.createUser.handle(new CreateUser("Maria", Set.of(Role.OWNER), new Pin("2468")));
        UserAccount mariaSignedIn = workflow.users.get(maria);
        // Ivan takes the owner role from Maria while she is still signed in with it.
        workflow.updateUser.handle(new UpdateUser(maria, "Maria", Set.of(Role.FRONT_DESK)));
        workflow.session.actor = mariaSignedIn.toActor();

        assertKey("access.lastOwner", () -> workflow.deactivate.handle(new DeactivateUser(owner.id())));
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
        assertKey("access.denied", () -> workflow.updateUser.handle(new UpdateUser(anna, "Anna", Set.of(Role.OWNER))));
        assertKey("access.denied", () -> workflow.resetPin.handle(new ResetPin(owner.id(), new Pin("0000"))));
        assertKey("access.denied", () -> workflow.deactivate.handle(new DeactivateUser(owner.id())));
        assertKey("access.denied", () -> workflow.reactivate.handle(new ReactivateUser(owner.id())));
        assertThat(workflow.users.all()).extracting(UserAccount::version).containsOnly(1L);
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
}
