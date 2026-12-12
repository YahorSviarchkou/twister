package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** People take turns at the shared PC, each signing in with their PIN. */
class SignInScenarioTest {

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();

    @Test
    void offersActivePeopleByName() {
        UserAccount oleg = workflow.person("oleg", "1111", Role.MECHANIC);
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        UserAccount boris = workflow.person("Boris", "3333", Role.MECHANIC);
        boris.deactivate();
        workflow.users.save(boris);

        assertThat(workflow.choices.handle(new SignInChoices()).people())
                .containsExactly(
                        new UserTile(anna.id(), "Anna", false, true, Optional.empty()),
                        new UserTile(oleg.id(), "oleg", false, true, Optional.empty()));
    }

    @Test
    void rightPinSignsInWithTheRolesOfTheAccount() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK, Role.MECHANIC);

        var result = workflow.signIn.handle(new SignIn(anna.id(), new Pin("2222")));

        assertThat(result).isInstanceOfSatisfying(SignInResult.SignedIn.class, signedIn -> {
            assertThat(signedIn.actor().userId()).isEqualTo(anna.id());
            assertThat(signedIn.actor().roles()).containsExactlyInAnyOrder(Role.FRONT_DESK, Role.MECHANIC);
            assertThat(signedIn.recoveryCodeMissing()).isFalse();
        });
    }

    @Test
    void deactivatedPersonCannotSignInAndLearnsNothingMore() {
        UserAccount boris = workflow.person("Boris", "3333", Role.MECHANIC);
        boris.deactivate();
        workflow.users.save(boris);

        assertThat(workflow.signIn.handle(new SignIn(boris.id(), new Pin("3333"))))
                .isEqualTo(new SignInResult.WrongPin());
    }

    @Test
    void fiveWrongPinsLockThePersonForAMinute() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        UserAccount oleg = workflow.person("Oleg", "1111", Role.MECHANIC);

        for (int attempt = 1; attempt < 5; attempt++) {
            assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000"))))
                    .isEqualTo(new SignInResult.WrongPin());
        }
        var lockedAt = AccessTestWorkflow.NOW.plus(Duration.ofMinutes(1));
        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000"))))
                .isEqualTo(new SignInResult.Locked(lockedAt));

        // Even the right PIN waits, while others are not affected.
        workflow.clock.advance(Duration.ofSeconds(59));
        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("2222"))))
                .isEqualTo(new SignInResult.Locked(lockedAt));
        assertThat(workflow.signIn.handle(new SignIn(oleg.id(), new Pin("1111"))))
                .isInstanceOf(SignInResult.SignedIn.class);

        workflow.clock.advance(Duration.ofSeconds(1));
        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("2222"))))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void afterALockTheCountStartsAgain() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        for (int attempt = 0; attempt < 5; attempt++) {
            workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000")));
        }
        workflow.clock.advance(Duration.ofMinutes(1));

        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000"))))
                .isEqualTo(new SignInResult.WrongPin());
    }

    @Test
    void aSuccessForgetsEarlierWrongPins() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        for (int attempt = 0; attempt < 4; attempt++) {
            workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000")));
        }
        workflow.signIn.handle(new SignIn(anna.id(), new Pin("2222")));

        for (int attempt = 0; attempt < 4; attempt++) {
            assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("0000"))))
                    .isEqualTo(new SignInResult.WrongPin());
        }
    }

    @Test
    void signedInPersonChangesTheirPin() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        workflow.signedInAs(anna);

        workflow.changeOwnPin.handle(new ChangeOwnPin(new Pin("2222"), new Pin("864200")));

        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("2222"))))
                .isEqualTo(new SignInResult.WrongPin());
        assertThat(workflow.signIn.handle(new SignIn(anna.id(), new Pin("864200"))))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void changingThePinNeedsTheCurrentOne() {
        UserAccount anna = workflow.person("Anna", "2222", Role.FRONT_DESK);
        workflow.signedInAs(anna);

        assertThatThrownBy(() -> workflow.changeOwnPin.handle(new ChangeOwnPin(new Pin("9999"), new Pin("1234"))))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo("access.pin.current.wrong"));
        assertThat(workflow.users.get(anna.id()).version()).isEqualTo(1);
    }

    @Test
    void changingThePinNeedsSomeoneSignedIn() {
        assertThatThrownBy(() -> workflow.changeOwnPin.handle(new ChangeOwnPin(new Pin("2222"), new Pin("1234"))))
                .isInstanceOfSatisfying(
                        NotSignedInException.class,
                        e -> assertThat(e.messageKey()).isEqualTo("access.notSignedIn"));
    }
}
