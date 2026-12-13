package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DeferredBackground;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessNotice;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.UserTile;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SignInViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInPrompts prompts = new SignInPrompts(
            workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, new DirectBackground());
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final SignInViewModel model = new SignInViewModel(
            workflow.signIn,
            workflow.signInByName,
            workflow.setOwnPin,
            session,
            prompts,
            modes,
            new DirectBackground());

    @Test
    void personSignsInWithTheKeypad() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        workflow.person("Oleg", "1111", Role.MECHANIC);
        var choices = workflow.choices.handle(new SignInChoices());
        model.show(choices.mode(), choices.people());
        assertThat(model.selectedProperty().get()).isNull();

        model.selectedProperty().set(model.people().getFirst());
        "2468".chars().forEach(digit -> model.press((char) digit));
        model.submit();

        assertThat(session.signedIn())
                .hasValueSatisfying(actor -> assertThat(actor.userId()).isEqualTo(anna.id()));
        assertThat(session.actorProperty().get()).isEqualTo(session.current());
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.errorKeyProperty().get()).isNull();
    }

    @Test
    void anOwnerWithoutASavedCodeIsOfferedOneWithThePinJustTyped() {
        UserAccount ivan = workflow.person("Ivan", "1357", Role.OWNER);
        model.show(SignInMode.PIN, List.of(new UserTile(ivan.id(), "Ivan", true, true, Optional.empty())));
        model.pinProperty().set("1357");
        model.submit();
        var windows = new OfferAccepted();

        prompts.run(session.current(), session.generation(), windows, () -> {});

        assertThat(windows.offered).isTrue();
        assertThat(windows.code).isNotNull();
        assertThat(workflow.users.get(ivan.id()).recoveryCode()).isPresent();
    }

    @Test
    void aLateSignInIsDroppedOnceSomeoneElseSignedIn() {
        var held = new HeldBackground();
        var slow = new SignInViewModel(
                workflow.signIn, workflow.signInByName, workflow.setOwnPin, session, prompts, modes, held);
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        UserAccount oleg = workflow.person("Oleg", "1111", Role.MECHANIC);
        slow.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));
        slow.pinProperty().set("2468");
        slow.submit();

        session.signIn(oleg.toActor());
        held.finishAll();

        assertThat(session.current().userId()).isEqualTo(oleg.id());
        assertThat(slow.busyProperty().get()).isFalse();
    }

    @Test
    void theOnlyPersonIsPickedAtOnce() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);

        model.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        assertThat(model.selectedProperty().get().userId()).isEqualTo(anna.id());
    }

    @Test
    void wrongPinIsClearedAndExplained() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        model.pinProperty().set("1357");
        model.submit();

        assertThat(session.signedIn()).isEmpty();
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.pin.wrong");
    }

    @Test
    void fifthWrongPinLocksThePerson() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        for (int attempt = 0; attempt < 5; attempt++) {
            model.pinProperty().set("1357");
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.locked");
    }

    @Test
    void tooShortPinIsNotSent() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        model.press('2');
        model.press('4');
        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(model.pinProperty().get()).isEqualTo("24");
    }

    @Test
    void keypadTakesSixDigitsAtMostAndDeletesTheLast() {
        model.press('x');
        for (char digit : "1234567".toCharArray()) {
            model.press(digit);
        }
        assertThat(model.pinProperty().get()).isEqualTo("123456");

        model.backspace();
        assertThat(model.pinProperty().get()).isEqualTo("12345");

        model.pinProperty().set("");
        model.backspace();
        assertThat(model.pinProperty().get()).isEmpty();
    }

    @Test
    void pickingSomeoneElseClearsThePinAndTheError() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        UserAccount oleg = workflow.person("Oleg", "1111", Role.MECHANIC);
        model.show(
                SignInMode.PIN,
                List.of(
                        new UserTile(anna.id(), "Anna", false, true, Optional.empty()),
                        new UserTile(oleg.id(), "Oleg", false, true, Optional.empty())));
        model.selectedProperty().set(model.people().getFirst());
        model.pinProperty().set("0000");
        model.submit();

        model.selectedProperty().set(model.people().getLast());

        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.errorKeyProperty().get()).isNull();
    }

    @Test
    void nothingHappensWithoutAPerson() {
        model.pinProperty().set("2468");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void inNamePickModeAClickOnTheNameSignsIn() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        var choices = workflow.choices.handle(new SignInChoices());
        model.show(choices.mode(), choices.people());
        assertThat(model.selectedProperty().get())
                .as("not picked at once: signing out would sign her in again")
                .isNull();

        model.pick(model.people().getFirst());

        assertThat(session.signedIn())
                .hasValueSatisfying(actor -> assertThat(actor.userId()).isEqualTo(anna.id()));
        assertThat(session.signedInByName()).isTrue();
        assertThat(session.hasPin()).isTrue();
        assertThat(model.errorKeyProperty().get()).isNull();
    }

    @Test
    void aNamePickOfSomeoneWithoutAPinTellsTheSessionSo() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        UserAccount oleg = withoutPin("Oleg");
        var choices = workflow.choices.handle(new SignInChoices());
        model.show(choices.mode(), choices.people());

        model.pick(model.people().getFirst());

        assertThat(session.signedIn())
                .hasValueSatisfying(actor -> assertThat(actor.userId()).isEqualTo(oleg.id()));
        assertThat(session.hasPin()).isFalse();
    }

    @Test
    void aNameSignInThatFinishesAfterPinCameBackIsDropped() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        var deferred = new DeferredBackground();
        var slow = new SignInViewModel(
                workflow.signIn, workflow.signInByName, workflow.setOwnPin, session, prompts, modes, deferred);
        slow.show(SignInMode.NAME_PICK, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));
        // The name is admitted under NAME_PICK; the answer arrives after the owner's switch to PIN is known.
        slow.pick(slow.people().getFirst());
        workflow.accessSettings.save(new AccessSettings(SignInMode.PIN, 1));
        modes.changed(SignInMode.PIN, 2);

        deferred.deliverAll();

        assertThat(session.signedIn()).isEmpty();
        assertThat(slow.busyProperty().get()).isFalse();
    }

    @Test
    void inPinModeAClickOnTheNameAloneSignsNobodyIn() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(SignInMode.PIN, List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        model.pick(model.people().getFirst());

        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void aPersonWithoutAPinSetsOneAndIsSignedIn() {
        UserAccount oleg = withoutPin("Oleg");
        var choices = workflow.choices.handle(new SignInChoices());
        model.show(choices.mode(), choices.people());
        assertThat(model.settingPinProperty().get()).isTrue();

        model.newPinProperty().set("2468");
        model.newPinRepeatProperty().set("2469");
        model.setPin();
        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");
        assertThat(session.signedIn()).isEmpty();

        model.newPinRepeatProperty().set("2468");
        model.setPin();

        assertThat(session.signedIn())
                .hasValueSatisfying(actor -> assertThat(actor.userId()).isEqualTo(oleg.id()));
        assertThat(workflow.users.get(oleg.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("2468")));
        assertThat(model.newPinProperty().get()).isEmpty();
    }

    @Test
    void aPinTypedForAnAccountWithoutOneLeadsToTheSetPinStep() {
        UserAccount oleg = withoutPin("Oleg");
        // The list was read before the PIN was gone.
        model.show(SignInMode.PIN, List.of(new UserTile(oleg.id(), "Oleg", false, true, Optional.empty())));
        assertThat(model.settingPinProperty().get()).isFalse();
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.settingPinProperty().get()).isTrue();
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void backLeavesTheSetPinStep() {
        withoutPin("Oleg");
        var choices = workflow.choices.handle(new SignInChoices());
        model.show(choices.mode(), choices.people());

        model.back();

        assertThat(model.selectedProperty().get()).isNull();
        assertThat(model.settingPinProperty().get()).isFalse();
    }

    private UserAccount withoutPin(String name) {
        var account =
                UserAccount.createWithoutPin(UserId.newId(), name, Set.of(Role.MECHANIC), workflow.hasher.hashRandom());
        workflow.users.save(account);
        return workflow.users.get(account.id());
    }

    private static final class OfferAccepted implements SignInPrompts.Windows {

        boolean offered;
        RecoveryCode code;

        @Override
        public void code(UserId owner, RecoveryCode shown) {
            code = shown;
        }

        @Override
        public boolean offerCode() {
            offered = true;
            return true;
        }

        @Override
        public boolean notices(List<AccessNotice> notices) {
            return false;
        }

        @Override
        public void error(String key) {
            throw new AssertionError(key);
        }
    }
}
