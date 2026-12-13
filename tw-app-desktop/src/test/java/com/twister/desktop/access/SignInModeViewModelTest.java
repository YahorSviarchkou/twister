package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DeferredBackground;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignInModeViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final SignInModeViewModel model = model(new DirectBackground());
    private UserAccount owner;

    @BeforeEach
    void ownerIsSignedIn() {
        owner = workflow.person("Ivan", "1357", Role.OWNER);
        session.signIn(owner.toActor());
    }

    @Test
    void withSomeoneElseAtWorkTheOwnerConfirmsTheWarningBeforePinGoesOff() {
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.prepare(SignInMode.NAME_PICK);
        assertThat(model.warnsProperty().get()).isTrue();
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("signInMode.off.confirmRequired");
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);

        model.warningConfirmedProperty().set(true);
        model.submit();

        assertThat(model.doneProperty().get()).isTrue();
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.NAME_PICK);
        assertThat(modes.mode()).isEqualTo(SignInMode.NAME_PICK);
        assertThat(session.signedIn()).as("the owner stays signed in").isPresent();
    }

    @Test
    void theSwitchOffCanBeSentOnlyWhileTheWarningIsConfirmed() {
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        var held = new HeldBackground();
        var slow = model(held);
        slow.prepare(SignInMode.NAME_PICK);
        assertThat(slow.canSubmitProperty().get()).as("before the preview").isFalse();
        held.finishAll();
        assertThat(slow.canSubmitProperty().get()).as("warning not confirmed").isFalse();

        slow.warningConfirmedProperty().set(true);
        assertThat(slow.canSubmitProperty().get()).isTrue();
        slow.warningConfirmedProperty().set(false);
        assertThat(slow.canSubmitProperty().get()).isFalse();

        slow.warningConfirmedProperty().set(true);
        slow.pinProperty().set("1357");
        slow.submit();
        assertThat(slow.busyProperty().get()).isTrue();
        assertThat(slow.canSubmitProperty().get()).as("while the switch runs").isFalse();
    }

    @Test
    void theSwitchOffWithoutAWarningNeedsNoConfirmation() {
        model.prepare(SignInMode.NAME_PICK);

        assertThat(model.warnsProperty().get()).isFalse();
        assertThat(model.canSubmitProperty().get()).isTrue();
    }

    @Test
    void theSwitchOnNeedsNoConfirmation() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.prepare(SignInMode.PIN);

        assertThat(model.canSubmitProperty().get()).isTrue();
    }

    @Test
    void anOwnerWithoutACodeGetsOneSwitchingPinOff() {
        model.prepare(SignInMode.NAME_PICK);
        assertThat(model.warnsProperty().get()).as("nobody else works here").isFalse();
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.doneProperty().get()).isTrue();
        assertThat(model.issued()).isNotNull();
        assertThat(workflow.users.get(owner.id()).recoveryCode())
                .contains(workflow.recoveryHasher.hash(model.issued()));
    }

    @Test
    void switchingPinOnListsWhoHasNoPinAndEndsTheSession() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        workflow.users.save(UserAccount.createWithoutPin(
                UserId.newId(), "Oleg", Set.of(Role.MECHANIC), workflow.hasher.hashRandom()));
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.prepare(SignInMode.PIN);
        assertThat(model.withoutPin()).containsExactly("Oleg");
        assertThat(model.warnsProperty().get()).isFalse();
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.doneProperty().get()).isTrue();
        assertThat(model.issued()).isNull();
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);
        assertThat(modes.mode()).isEqualTo(SignInMode.PIN);
        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void aWrongPinIsClearedAndExplainedAndChangesNothing() {
        model.prepare(SignInMode.NAME_PICK);
        model.pinProperty().set("2468");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.pin.wrong");
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.doneProperty().get()).isFalse();
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);
    }

    @Test
    void fiveWrongPinsLockTheOwner() {
        model.prepare(SignInMode.NAME_PICK);
        for (int attempt = 0; attempt < 5; attempt++) {
            model.pinProperty().set("2468");
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.locked");
    }

    @Test
    void aMalformedPinIsNotSent() {
        model.prepare(SignInMode.NAME_PICK);
        model.pinProperty().set("12");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(model.pinProperty().get()).isEqualTo("12");
    }

    @Test
    void aSwitchQueuedBeforeASignOutDoesNotRun() {
        var held = new HeldBackground();
        var slow = model(held);
        slow.prepare(SignInMode.NAME_PICK);
        held.finishAll();
        slow.pinProperty().set("1357");
        slow.submit();

        session.lock();
        session.signIn(owner.toActor());
        held.finishAll();

        assertThat(slow.doneProperty().get()).isFalse();
        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);
    }

    @Test
    void nothingIsSentBeforeThePreviewHasLoaded() {
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        var held = new HeldBackground();
        var slow = model(held);
        slow.prepare(SignInMode.NAME_PICK);
        slow.pinProperty().set("1357");

        slow.submit();

        assertThat(slow.readyProperty().get()).isFalse();
        assertThat(held.waiting()).as("only the preview").isEqualTo(1);
        held.finishAll();
        assertThat(slow.readyProperty().get()).isTrue();
        assertThat(slow.warnsProperty().get()).isTrue();
    }

    @Test
    void aFailedPreviewKeepsTheSwitchOff() {
        session.signIn(workflow.person("Anna", "2468", Role.FRONT_DESK).toActor());

        model.prepare(SignInMode.NAME_PICK);
        model.pinProperty().set("2468");
        model.submit();

        assertThat(model.readyProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);
    }

    @Test
    void someoneAddedAfterThePreviewBringsTheWarningBack() {
        model.prepare(SignInMode.NAME_PICK);
        assertThat(model.warnsProperty().get()).isFalse();
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.signInMode.warningNotConfirmed");
        assertThat(model.warnsProperty().get()).isTrue();
        assertThat(workflow.accessSettings.load().mode()).isEqualTo(SignInMode.PIN);
    }

    @Test
    void aSessionGotByNameWhileTheSwitchRanEndsWhenPinIsBack() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        var anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        var deferred = new DeferredBackground();
        var racing = model(deferred);
        racing.prepare(SignInMode.PIN);
        deferred.deliverAll();
        racing.pinProperty().set("1357");
        racing.submit();

        session.lock();
        session.signInByName(anna.toActor(), true);
        deferred.deliverAll();

        assertThat(session.signedIn()).isEmpty();
        assertThat(modes.mode()).isEqualTo(SignInMode.PIN);
        assertThat(racing.doneProperty().get()).as("not the session that asked").isFalse();
    }

    private SignInModeViewModel model(Background background) {
        return new SignInModeViewModel(
                workflow.changeSignInMode, workflow.listUsers, workflow.peopleWithoutPin, modes, session, background);
    }
}
