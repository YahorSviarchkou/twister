package com.twister.workflow.access;

import static com.twister.workflow.access.AccessEventKind.OWNER_PIN_RESET;
import static com.twister.workflow.access.AccessEventKind.RECOVERED_WITH_CODE;
import static com.twister.workflow.access.AccessEventKind.RECOVERY_CODE_ISSUED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class RecoveryScenarioTest {

    private static final Pin OLD_PIN = new Pin("1357");
    private static final Pin NEW_PIN = new Pin("2468");
    private static final String WRONG_CODE = "2345-ABCD";

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();

    @Test
    void recoverySignsTheOwnerInAndReplacesBothCredentials() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        workflow.session.actor = first.actor();
        workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, first.code()));
        assertThat(workflow.signIn.handle(new SignIn(owner, OLD_PIN)))
                .isEqualTo(new SignInResult.SignedIn(first.actor(), false, true));
        workflow.session.actor = null;
        workflow.clock.advance(Duration.ofMinutes(2));
        String typed = " " + first.code().formatted().toLowerCase(Locale.ROOT) + " ";

        var result = workflow.recover.handle(new RecoverWithCode(owner, typed, NEW_PIN));

        assertThat(result).isInstanceOfSatisfying(RecoveryResult.Recovered.class, recovered -> {
            assertThat(recovered.actor()).isEqualTo(first.actor());
            assertThat(recovered.newCode()).isNotEqualTo(first.code());
            assertThat(workflow.users.get(owner).recoveryCode())
                    .contains(workflow.recoveryHasher.hash(recovered.newCode()));
        });
        assertThat(workflow.users.get(owner).hasSavedRecoveryCode()).isFalse();
        assertThat(workflow.signIn.handle(new SignIn(owner, OLD_PIN))).isEqualTo(new SignInResult.WrongPin());
        assertThat(workflow.signIn.handle(new SignIn(owner, NEW_PIN)))
                .isEqualTo(new SignInResult.SignedIn(first.actor(), true, true));
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, typed, OLD_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertThat(workflow.accessEvents.latest(owner, RECOVERED_WITH_CODE)).hasValueSatisfying(event -> {
            assertThat(event.actor()).isEqualTo(owner);
            assertThat(event.at()).isEqualTo(workflow.clock.instant());
        });
    }

    @Test
    void issueAndRecoveryShareThePinLockAndMalformedCodesDoNotCount() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        workflow.session.actor = first.actor();
        assertThat(workflow.signIn.handle(new SignIn(owner, NEW_PIN))).isEqualTo(new SignInResult.WrongPin());
        assertThat(workflow.issueCode.handle(new IssueRecoveryCode(owner, NEW_PIN)))
                .isEqualTo(new RecoveryCodeIssue.WrongPin());
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, WRONG_CODE, NEW_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, WRONG_CODE, NEW_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertKey(
                "access.recovery.code.format",
                () -> workflow.recover.handle(new RecoverWithCode(owner, "bad", NEW_PIN)));
        assertThat(workflow.attempts.lockedUntil(owner)).isEmpty();

        var until = workflow.clock.instant().plus(Duration.ofMinutes(1));
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, WRONG_CODE, NEW_PIN)))
                .isEqualTo(new RecoveryResult.Locked(until));
        assertThat(workflow.issueCode.handle(new IssueRecoveryCode(owner, OLD_PIN)))
                .isEqualTo(new RecoveryCodeIssue.Locked(until));
        assertThat(workflow.signIn.handle(new SignIn(owner, OLD_PIN))).isEqualTo(new SignInResult.Locked(until));
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, "bad", NEW_PIN)))
                .isEqualTo(new RecoveryResult.Locked(until));

        workflow.clock.advance(Duration.ofMinutes(1));
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, WRONG_CODE, NEW_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertThat(workflow.recover.handle(
                        new RecoverWithCode(owner, first.code().value(), NEW_PIN)))
                .isInstanceOf(RecoveryResult.Recovered.class);
        for (int i = 0; i < 4; i++) {
            assertThat(workflow.signIn.handle(new SignIn(owner, OLD_PIN))).isEqualTo(new SignInResult.WrongPin());
        }
    }

    @Test
    void aCodeCannotDistinguishMissingInactiveNonOwnerAndCodeLessAccounts() {
        UserId staff = workflow.person("Staff", "1357", Role.MECHANIC).id();
        UserId newOwner = workflow.person("New owner", "1357", Role.OWNER).id();
        var inactive = workflow.person("Inactive", "1357", Role.OWNER);
        inactive.deactivate();
        workflow.users.save(inactive);

        for (UserId id : Set.of(UserId.newId(), staff, newOwner, inactive.id())) {
            for (int i = 0; i < 4; i++) {
                assertThat(workflow.recover.handle(new RecoverWithCode(id, WRONG_CODE, NEW_PIN)))
                        .isEqualTo(new RecoveryResult.WrongCode());
            }
            assertThat(workflow.recover.handle(new RecoverWithCode(id, WRONG_CODE, NEW_PIN)))
                    .isInstanceOf(RecoveryResult.Locked.class);
        }
    }

    @Test
    void issuingAgainRevokesThePreviousCodeAndClearsConfirmation() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        workflow.session.actor = first.actor();
        workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, first.code()));
        workflow.clock.advance(Duration.ofMinutes(2));

        RecoveryCode replacement = issue(OLD_PIN);

        assertThat(replacement).isNotEqualTo(first.code());
        assertThat(workflow.users.get(owner).hasSavedRecoveryCode()).isFalse();
        assertThat(workflow.users.get(owner).recoveryCode()).contains(workflow.recoveryHasher.hash(replacement));
        assertThat(workflow.recover.handle(
                        new RecoverWithCode(owner, first.code().formatted(), NEW_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertThat(workflow.accessEvents.latest(owner, RECOVERY_CODE_ISSUED))
                .hasValueSatisfying(event -> assertThat(event.at()).isEqualTo(workflow.clock.instant()));
    }

    @Test
    void onlyTheShownCodeOfTheSignedInOwnerIsConfirmed() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        workflow.session.actor = first.actor();
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), OLD_PIN, OLD_PIN));

        assertThatThrownBy(() -> workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(anna, first.code())))
                .isInstanceOf(NotSignedInException.class);
        RecoveryCode replacement = issue(OLD_PIN);
        assertKey(
                "access.recovery.replaced",
                () -> workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, first.code())));
        assertThat(workflow.users.get(owner).hasSavedRecoveryCode()).isFalse();

        workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, replacement));
        assertThat(workflow.users.get(owner).hasSavedRecoveryCode()).isTrue();
    }

    @Test
    void aRequestOfAnotherOwnerReplacesNoCodeAndCountsNoAttempt() {
        FirstOwner first = firstOwner();
        UserId ivan = first.actor().userId();
        workflow.session.actor = first.actor();
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), OLD_PIN, OLD_PIN));
        workflow.signedInAs(workflow.users.get(anna));

        assertThatThrownBy(() -> workflow.issueCode.handle(new IssueRecoveryCode(ivan, OLD_PIN)))
                .isInstanceOf(NotSignedInException.class);
        assertThatThrownBy(() -> workflow.issueCode.handle(new IssueRecoveryCode(ivan, NEW_PIN)))
                .isInstanceOf(NotSignedInException.class);

        assertThat(workflow.users.get(anna).recoveryCode()).isEmpty();
        assertThat(workflow.users.get(ivan).recoveryCode()).contains(workflow.recoveryHasher.hash(first.code()));
        assertThat(workflow.attempts.lockedUntil(anna)).isEmpty();
        for (int i = 0; i < 4; i++) {
            assertThat(workflow.issueCode.handle(new IssueRecoveryCode(anna, NEW_PIN)))
                    .isEqualTo(new RecoveryCodeIssue.WrongPin());
        }
    }

    @Test
    void anOwnerCannotResetTheirOwnPinAndKeepsTheirCode() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        workflow.session.actor = first.actor();

        assertKey("access.self", () -> workflow.resetPin.handle(new ResetPin(owner, NEW_PIN)));
        assertThat(workflow.users.get(owner).recoveryCode()).contains(workflow.recoveryHasher.hash(first.code()));
        assertThat(workflow.accessEvents.latest(owner, OWNER_PIN_RESET)).isEmpty();
    }

    @Test
    void confirmingRequiresACodeAndIssueChecksTheStoredOwnerRole() {
        FirstOwner manager = firstOwner();
        workflow.session.actor = manager.actor();
        UserId owner = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), OLD_PIN, OLD_PIN));
        var account = workflow.users.get(owner);
        workflow.signedInAs(account);
        assertKey(
                "access.recovery.none",
                () -> workflow.confirmCode.handle(new ConfirmRecoveryCodeSaved(owner, manager.code())));
        workflow.session.actor = manager.actor();
        workflow.updateUser.handle(
                new UpdateUser(owner, workflow.versionOf(owner), "Anna", Set.of(Role.MECHANIC), OLD_PIN));

        workflow.session.actor = account.toActor();
        assertKey("access.recovery.notOwner", () -> issue(OLD_PIN));
        workflow.signedInAs(account);
        assertKey("access.recovery.notOwner", () -> issue(OLD_PIN));
    }

    @Test
    void aManagerResetRevokesTheCodeAndRecordsBothPeople() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        var manager = workflow.person("Oleg", "1111", Role.OWNER);
        workflow.signedInAs(manager);

        workflow.resetPin.handle(new ResetPin(owner, NEW_PIN, new Pin("1111")));

        assertThat(workflow.users.get(owner).recoveryCode()).isEmpty();
        assertThat(workflow.recover.handle(
                        new RecoverWithCode(owner, first.code().value(), OLD_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
        assertThat(workflow.signIn.handle(new SignIn(owner, NEW_PIN)))
                .isEqualTo(new SignInResult.SignedIn(first.actor(), true, true));
        assertThat(workflow.accessEvents.latest(owner, OWNER_PIN_RESET)).hasValueSatisfying(event -> {
            assertThat(event.actor()).isEqualTo(manager.id());
            assertThat(event.at()).isEqualTo(workflow.clock.instant());
        });
    }

    @Test
    void deactivationAndDemotionRevokeRecoveryCodes() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        var manager = workflow.person("Oleg", "1111", Role.OWNER);
        workflow.signedInAs(manager);
        workflow.deactivate.handle(new DeactivateUser(owner, new Pin("1111")));
        assertThat(workflow.users.get(owner).recoveryCode()).isEmpty();
        workflow.reactivate.handle(new ReactivateUser(owner, new Pin("1111")));
        workflow.session.actor = first.actor();
        RecoveryCode replacement = issue(OLD_PIN);

        workflow.signedInAs(manager);
        workflow.updateUser.handle(
                new UpdateUser(owner, workflow.versionOf(owner), "Ivan", Set.of(Role.FRONT_DESK), new Pin("1111")));

        assertThat(workflow.users.get(owner).recoveryCode()).isEmpty();
        assertThat(workflow.recover.handle(new RecoverWithCode(owner, replacement.value(), NEW_PIN)))
                .isEqualTo(new RecoveryResult.WrongCode());
    }

    @Test
    void theLatestRecoveryAppearsOnTheTileForSevenDays() {
        FirstOwner first = firstOwner();
        UserId owner = first.actor().userId();
        var recovered = (RecoveryResult.Recovered)
                workflow.recover.handle(new RecoverWithCode(owner, first.code().value(), NEW_PIN));
        workflow.clock.advance(Duration.ofDays(6));
        workflow.recover.handle(new RecoverWithCode(owner, recovered.newCode().value(), OLD_PIN));
        var latest = workflow.clock.instant();

        workflow.clock.advance(Duration.ofDays(7));
        assertThat(workflow.choices.handle(new SignInChoices()).people())
                .singleElement()
                .satisfies(tile -> {
                    assertThat(tile.owner()).isTrue();
                    assertThat(tile.recoveredAt()).contains(latest);
                });

        workflow.clock.advance(Duration.ofNanos(1));
        assertThat(workflow.choices.handle(new SignInChoices()).people())
                .singleElement()
                .satisfies(tile -> assertThat(tile.recoveredAt()).isEmpty());
    }

    @Test
    void recoveryHashesUseBcryptAndMatchCanonicalCodes() {
        var hasher = new BCryptRecoveryCodeHasher();
        var code = RecoveryCode.parse(WRONG_CODE);
        var hash = hasher.hash(code);

        assertThat(hash.value()).startsWith("{bcrypt}");
        assertThat(hasher.hash(code)).isNotEqualTo(hash);
        assertThat(hasher.matches(RecoveryCode.parse("2345 abcd"), hash)).isTrue();
        assertThat(hasher.matches(RecoveryCode.parse("2345 ABCE"), hash)).isFalse();
    }

    private FirstOwner firstOwner() {
        return workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", OLD_PIN));
    }

    private RecoveryCode issue(Pin pin) {
        return ((RecoveryCodeIssue.Issued) workflow.issueCode.handle(
                        new IssueRecoveryCode(workflow.session.current().userId(), pin)))
                .code();
    }

    private static void assertKey(String key, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo(key));
    }
}
