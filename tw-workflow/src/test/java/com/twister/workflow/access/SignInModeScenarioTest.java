package com.twister.workflow.access;

import static com.twister.domain.access.SignInMode.NAME_PICK;
import static com.twister.domain.access.SignInMode.PIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.NotActiveOwnerException;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.NotFoundException;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SignInModeScenarioTest {

    private static final Pin OWNER_PIN = new Pin("1357");
    private static final Pin STAFF_PIN = new Pin("2468");
    private static final Pin WRONG_PIN = new Pin("0000");

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private final UserId owner =
            workflow.person("Anna", OWNER_PIN.digits(), Role.OWNER).id();

    @Test
    void switchingOffIssuesAMissingRecoveryCodeAndLogsTheTransition() {
        assertThat(workflow.showSignInMode.handle(new ShowSignInMode()).mode()).isEqualTo(PIN);
        assertKey("access.signIn.pinRequired", () -> workflow.signInByName.handle(new SignInByName(owner)));
        workflow.signedInAs(workflow.users.get(owner));

        var code = switchMode(NAME_PICK).recoveryCode().orElseThrow();

        assertThat(workflow.showSignInMode.handle(new ShowSignInMode()).mode()).isEqualTo(NAME_PICK);
        var storedOwner = workflow.users.get(owner);
        assertThat(storedOwner.recoveryCode()).contains(workflow.recoveryHasher.hash(code));
        assertThat(storedOwner.hasSavedRecoveryCode()).isFalse();
        assertThat(workflow.accessEvents.after(0))
                .extracting(AccessEvent::kind, AccessEvent::subject, AccessEvent::actor, AccessEvent::modeChange)
                .containsExactly(
                        tuple(AccessEventKind.RECOVERY_CODE_ISSUED, owner, owner, Optional.empty()),
                        tuple(
                                AccessEventKind.SIGN_IN_MODE_CHANGED,
                                owner,
                                owner,
                                Optional.of(new AccessEvent.ModeChange(PIN, NAME_PICK))));

        assertThat(switchMode(NAME_PICK).recoveryCode()).isEmpty();
        assertThat(workflow.accessSettings.load()).isEqualTo(new AccessSettings(NAME_PICK, 1));
        assertThat(workflow.accessEvents.lastSeq()).isEqualTo(2);

        workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, code));
        assertThat(switchMode(PIN).recoveryCode()).isEmpty();
        assertThat(workflow.showSignInMode.handle(new ShowSignInMode()).mode()).isEqualTo(PIN);
        assertThat(switchMode(NAME_PICK).recoveryCode()).isEmpty();
        assertThat(workflow.users.get(owner).recoveryCode()).contains(workflow.recoveryHasher.hash(code));
        assertThat(workflow.accessEvents.after(2))
                .extracting(AccessEvent::modeChange)
                .containsExactly(
                        Optional.of(new AccessEvent.ModeChange(NAME_PICK, PIN)),
                        Optional.of(new AccessEvent.ModeChange(PIN, NAME_PICK)));
    }

    @Test
    void changingModeNeedsTheCurrentActorToBeAnActiveOwner() {
        var command = new ChangeSignInMode(owner, NAME_PICK, WRONG_PIN, true);
        assertThatThrownBy(() -> workflow.changeSignInMode.handle(command)).isInstanceOf(NotSignedInException.class);

        var staff = workflow.person("Boris", STAFF_PIN.digits(), Role.MECHANIC);
        workflow.signedInAs(staff);
        assertThatThrownBy(() -> workflow.changeSignInMode.handle(command)).isInstanceOf(NotSignedInException.class);
        assertThatThrownBy(() ->
                        workflow.changeSignInMode.handle(new ChangeSignInMode(staff.id(), NAME_PICK, STAFF_PIN, true)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workflow.peopleWithoutPin.handle(new PeopleWithoutPin()))
                .isInstanceOf(AccessDeniedException.class);

        var account = workflow.users.get(owner);
        workflow.signedInAs(account);
        account.deactivate();
        workflow.users.save(account);
        assertThatThrownBy(() -> workflow.changeSignInMode.handle(command)).isInstanceOf(NotActiveOwnerException.class);
        assertThat(workflow.accessSettings.load()).isEqualTo(AccessSettings.defaults());
        assertThat(workflow.accessEvents.after(0)).isEmpty();
    }

    @Test
    void modeChangesShareTheLockoutWithPinAndRecoveryChecksButNamePickDoesNot() {
        workflow.signedInAs(workflow.users.get(owner));
        switchMode(NAME_PICK);
        var wrong = new ChangeSignInMode(owner, PIN, WRONG_PIN, true);
        assertThat(workflow.signIn.handle(new SignIn(owner, WRONG_PIN))).isEqualTo(new SignInResult.WrongPin());
        assertThat(workflow.changeSignInMode.handle(wrong)).isEqualTo(new ChangeSignInModeResult.WrongPin());
        assertThat(workflow.issueCode.handle(new IssueRecoveryCode(owner, WRONG_PIN)))
                .isEqualTo(new RecoveryCodeIssue.WrongPin());
        assertThat(workflow.changeSignInMode.handle(wrong)).isEqualTo(new ChangeSignInModeResult.WrongPin());

        var until = AccessTestWorkflow.NOW.plus(SignInAttempts.LOCK);
        assertThat(workflow.changeSignInMode.handle(wrong)).isEqualTo(new ChangeSignInModeResult.Locked(until));
        assertThat(workflow.signInByName
                        .handle(new SignInByName(owner))
                        .signedIn()
                        .actor()
                        .userId())
                .isEqualTo(owner);
        assertThat(workflow.changeSignInMode.handle(new ChangeSignInMode(owner, PIN, OWNER_PIN, true)))
                .isEqualTo(new ChangeSignInModeResult.Locked(until));
        assertThat(workflow.showSignInMode.handle(new ShowSignInMode()).mode()).isEqualTo(NAME_PICK);

        workflow.clock.advance(Duration.ofMinutes(1));
        assertThat(switchMode(PIN).mode()).isEqualTo(PIN);
    }

    @Test
    void staffWithoutAPinChooseTheirNameAndSetAPinWhenPinSignInResumes() {
        workflow.signedInAs(workflow.users.get(owner));
        var create = new CreateUser("Boris", Set.of(Role.MECHANIC), null);
        assertKey("access.pin.required", () -> workflow.createUser.handle(create));
        switchMode(NAME_PICK);
        UserId staff = workflow.createUser.handle(create);
        UserId inactive = workflow.createUser.handle(new CreateUser("Daria", Set.of(Role.FRONT_DESK), null));
        workflow.deactivate.handle(new DeactivateUser(inactive));
        var command = new SetOwnPin(staff, STAFF_PIN);

        assertThat(workflow.signInByName
                        .handle(new SignInByName(staff))
                        .signedIn()
                        .actor()
                        .roles())
                .containsExactly(Role.MECHANIC);
        assertThat(workflow.signIn.handle(new SignIn(staff, WRONG_PIN))).isEqualTo(new SignInResult.WrongPin());
        assertThatThrownBy(() -> workflow.signInByName.handle(new SignInByName(inactive)))
                .isInstanceOf(NotFoundException.class);
        assertKey("access.signIn.pinModeRequired", () -> workflow.setOwnPin.handle(command));
        var choices = workflow.choices.handle(new SignInChoices());
        assertThat(choices.mode()).isEqualTo(NAME_PICK);
        assertThat(choices.people())
                .extracting(UserTile::userId, UserTile::hasPin)
                .containsExactly(tuple(owner, true), tuple(staff, false));
        assertThat(workflow.peopleWithoutPin.handle(new PeopleWithoutPin()))
                .extracting(UserSummary::userId)
                .containsExactly(staff);

        switchMode(PIN);
        workflow.session.actor = null;
        assertThatThrownBy(() -> workflow.setOwnPin.handle(new SetOwnPin(inactive, STAFF_PIN)))
                .isInstanceOf(NotFoundException.class);
        for (int attempt = 0; attempt < SignInAttempts.MAX_FAILURES; attempt++) {
            assertThat(workflow.signIn.handle(new SignIn(staff, WRONG_PIN))).isEqualTo(new SignInResult.PinNotSet());
        }
        assertThat(workflow.attempts.lockedUntil(staff)).isEmpty();
        var signedIn = workflow.setOwnPin.handle(command);
        assertThat(signedIn.actor().userId()).isEqualTo(staff);
        assertThat(workflow.signIn.handle(new SignIn(staff, STAFF_PIN))).isEqualTo(signedIn);
        assertKey("access.pin.alreadySet", () -> workflow.setOwnPin.handle(new SetOwnPin(staff, WRONG_PIN)));
        assertThat(workflow.users.get(staff).pinHash()).isEqualTo(workflow.hasher.hash(STAFF_PIN));
    }

    @Test
    void aPersonWithoutAPinSetsTheirFirstOneFromTheShellAndSignsInWithItOncePinIsBack() {
        var command = new SetMissingOwnPin(STAFF_PIN);
        assertThatThrownBy(() -> workflow.setMissingOwnPin.handle(command)).isInstanceOf(NotSignedInException.class);
        workflow.signedInAs(workflow.users.get(owner));
        switchMode(NAME_PICK);
        UserId boris = workflow.createUser.handle(new CreateUser("Boris", Set.of(Role.MECHANIC), null));
        UserId carl = workflow.createUser.handle(new CreateUser("Carl", Set.of(Role.MECHANIC), null));
        var picked = workflow.signInByName.handle(new SignInByName(boris)).signedIn();
        assertThat(picked.hasPin()).isFalse();
        workflow.session.actor = picked.actor();

        workflow.setMissingOwnPin.handle(command);

        assertThat(workflow.users.get(boris).pinHash()).isEqualTo(workflow.hasher.hash(STAFF_PIN));
        assertThat(workflow.users.get(carl).hasPin()).isFalse();
        assertThat(workflow.signInByName
                        .handle(new SignInByName(boris))
                        .signedIn()
                        .hasPin())
                .isTrue();
        assertKey("access.pin.alreadySet", () -> workflow.setMissingOwnPin.handle(new SetMissingOwnPin(WRONG_PIN)));
        assertThat(workflow.users.get(boris).pinHash()).isEqualTo(workflow.hasher.hash(STAFF_PIN));

        workflow.signedInAs(workflow.users.get(owner));
        switchMode(PIN);
        assertThat(workflow.signIn.handle(new SignIn(boris, STAFF_PIN)))
                .isEqualTo(new SignInResult.SignedIn(picked.actor(), false, true));
        assertThat(workflow.signIn.handle(new SignIn(carl, STAFF_PIN))).isEqualTo(new SignInResult.PinNotSet());
    }

    @Test
    void someoneDeactivatedWhileSignedInByNameCannotSetAFirstPin() {
        workflow.signedInAs(workflow.users.get(owner));
        switchMode(NAME_PICK);
        UserId boris = workflow.createUser.handle(new CreateUser("Boris", Set.of(Role.MECHANIC), null));
        var picked = workflow.signInByName.handle(new SignInByName(boris)).signedIn();
        workflow.deactivate.handle(new DeactivateUser(boris));
        workflow.session.actor = picked.actor();

        assertThatThrownBy(() -> workflow.setMissingOwnPin.handle(new SetMissingOwnPin(STAFF_PIN)))
                .isInstanceOf(NotFoundException.class);
        assertThat(workflow.users.get(boris).hasPin()).isFalse();
    }

    @Test
    void someoneWhoHasAPinChangesItWithTheCurrentOneInsteadOfSettingIt() {
        workflow.signedInAs(workflow.users.get(owner));

        assertKey("access.pin.alreadySet", () -> workflow.setMissingOwnPin.handle(new SetMissingOwnPin(STAFF_PIN)));
        switchMode(NAME_PICK);
        assertKey("access.pin.alreadySet", () -> workflow.setMissingOwnPin.handle(new SetMissingOwnPin(STAFF_PIN)));

        assertThat(workflow.users.get(owner).pinHash()).isEqualTo(workflow.hasher.hash(OWNER_PIN));
        assertThat(workflow.signInByName
                        .handle(new SignInByName(owner))
                        .signedIn()
                        .hasPin())
                .isTrue();
    }

    @Test
    void aResetPinAllowsAnAccountToBecomeAnOwner() {
        workflow.signedInAs(workflow.users.get(owner));
        switchMode(NAME_PICK);
        assertKey(
                "access.owner.pinRequired",
                () -> workflow.createUser.handle(new CreateUser("Boris", Set.of(Role.OWNER), null)));
        UserId staff = workflow.createUser.handle(new CreateUser("Boris", Set.of(Role.MECHANIC), null));
        var promote =
                new UpdateUser(staff, workflow.versionOf(staff), "Boris", Set.of(Role.MECHANIC, Role.OWNER), OWNER_PIN);
        assertKey("access.owner.pinRequired", () -> workflow.updateUser.handle(promote));

        workflow.resetPin.handle(new ResetPin(staff, STAFF_PIN));
        // The reset changed the account, so the list is read again.
        workflow.updateUser.handle(
                new UpdateUser(staff, workflow.versionOf(staff), "Boris", promote.roles(), OWNER_PIN));
        workflow.deactivate.handle(new DeactivateUser(staff, OWNER_PIN));
        workflow.reactivate.handle(new ReactivateUser(staff, OWNER_PIN));

        assertThat(workflow.peopleWithoutPin.handle(new PeopleWithoutPin())).isEmpty();
        var signedIn = workflow.signInByName.handle(new SignInByName(staff)).signedIn();
        assertThat(signedIn.actor().roles()).containsExactlyInAnyOrder(Role.MECHANIC, Role.OWNER);
        assertThat(workflow.signIn.handle(new SignIn(staff, STAFF_PIN))).isEqualTo(signedIn);
    }

    @Test
    void switchingPinOffWhileOthersWorkHereNeedsTheConfirmedWarning() {
        workflow.signedInAs(workflow.users.get(owner));
        workflow.person("Boris", STAFF_PIN.digits(), Role.MECHANIC);

        assertKey(
                "access.signInMode.warningNotConfirmed",
                () -> workflow.changeSignInMode.handle(new ChangeSignInMode(owner, NAME_PICK, OWNER_PIN, false)));
        assertThat(workflow.accessSettings.load()).isEqualTo(AccessSettings.defaults());
        assertThat(workflow.accessEvents.after(0)).isEmpty();

        var off = switchMode(NAME_PICK);
        assertThat(off.settingsVersion())
                .isEqualTo(workflow.accessSettings.load().version());
        assertThat(workflow.signInByName.handle(new SignInByName(owner)).settingsVersion())
                .isEqualTo(off.settingsVersion());
        var on = workflow.changeSignInMode.handle(new ChangeSignInMode(owner, PIN, OWNER_PIN, false));
        assertThat(on)
                .isInstanceOfSatisfying(
                        ChangeSignInModeResult.Changed.class,
                        changed -> assertThat(changed.settingsVersion()).isGreaterThan(off.settingsVersion()));
    }

    @Test
    void aSoleOwnerSwitchesPinOffWithoutTheWarning() {
        workflow.signedInAs(workflow.users.get(owner));

        assertThat(workflow.changeSignInMode.handle(new ChangeSignInMode(owner, NAME_PICK, OWNER_PIN, false)))
                .isInstanceOf(ChangeSignInModeResult.Changed.class);
    }

    @Test
    void inPinModeAnAccountWithoutAPinGetsOneBeforeItsRolesChangeOrItComesBack() {
        workflow.signedInAs(workflow.users.get(owner));
        switchMode(NAME_PICK);
        UserId boris = workflow.createUser.handle(new CreateUser("Boris", Set.of(Role.MECHANIC), null));
        UserId carl = workflow.createUser.handle(new CreateUser("Carl", Set.of(Role.MECHANIC), null));
        workflow.deactivate.handle(new DeactivateUser(boris));
        switchMode(PIN);

        assertKey("access.user.pinFirst", () -> workflow.reactivate.handle(new ReactivateUser(boris)));
        assertKey(
                "access.user.pinFirst",
                () -> workflow.updateUser.handle(
                        new UpdateUser(carl, workflow.versionOf(carl), "Carl", Set.of(Role.FRONT_DESK))));
        workflow.updateUser.handle(
                new UpdateUser(carl, workflow.versionOf(carl), "Carl Ivanov", Set.of(Role.MECHANIC)));
        assertThat(workflow.users.get(carl).displayName()).isEqualTo("Carl Ivanov");

        workflow.resetPin.handle(new ResetPin(boris, STAFF_PIN));
        workflow.reactivate.handle(new ReactivateUser(boris));
        assertThat(workflow.users.get(boris).active()).isTrue();
    }

    @Test
    void aCodeTheOwnerNeverConfirmedIsReplacedWhenPinGoesOffAgain() {
        workflow.signedInAs(workflow.users.get(owner));
        var unconfirmed = switchMode(NAME_PICK).recoveryCode().orElseThrow();
        switchMode(PIN);

        var replacement = switchMode(NAME_PICK).recoveryCode().orElseThrow();

        assertThat(replacement).isNotEqualTo(unconfirmed);
        assertThat(workflow.users.get(owner).recoveryCode()).contains(workflow.recoveryHasher.hash(replacement));
        assertThat(workflow.users.get(owner).hasSavedRecoveryCode()).isFalse();
    }

    private ChangeSignInModeResult.Changed switchMode(SignInMode mode) {
        var result = workflow.changeSignInMode.handle(new ChangeSignInMode(owner, mode, OWNER_PIN, true));
        assertThat(result).isInstanceOf(ChangeSignInModeResult.Changed.class);
        var changed = (ChangeSignInModeResult.Changed) result;
        assertThat(changed.mode()).isEqualTo(mode);
        return changed;
    }

    private static void assertKey(String key, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo(key));
    }
}
