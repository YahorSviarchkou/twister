package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.UserSummary;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChangePinViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final ChangePinViewModel model = model(new DirectBackground());
    private UserAccount owner;

    @BeforeEach
    void ownerIsSignedIn() {
        owner = workflow.person("Ivan", "1357", Role.OWNER);
        session.signIn(owner.toActor());
    }

    @Test
    void changesTheOwnPinAfterTheCurrentOne() {
        assertThat(model.asksCurrent()).isTrue();
        model.currentProperty().set("1357");
        model.nextProperty().set("864200");
        model.repeatProperty().set("864200");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.savedNoteKey()).isEqualTo("pin.changed");
        assertThat(workflow.users.get(owner.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("864200")));
    }

    @Test
    void wrongCurrentPinChangesNothing() {
        model.currentProperty().set("0000");
        model.nextProperty().set("8642");
        model.repeatProperty().set("8642");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.current.wrong");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void newPinsMustMatchAndBeValid() {
        model.currentProperty().set("1357");
        model.nextProperty().set("8642");
        model.repeatProperty().set("8643");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");

        model.nextProperty().set("86");
        model.repeatProperty().set("86");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
    }

    @Test
    void ownerResetsTheForgottenPinOfAnother() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.resetFor(new UserSummary(anna.id(), "Anna", anna.roles(), true, true, workflow.versionOf(anna.id())));
        assertThat(model.asksCurrent()).isFalse();
        model.nextProperty().set("1111");
        model.repeatProperty().set("1111");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.savedNoteKey()).as("the staff screen tells").isNull();
        assertThat(workflow.users.get(anna.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("1111")));
    }

    @Test
    void thePinOfAnotherOwnerIsResetWithOnesOwn() {
        UserAccount maria = workflow.person("Maria", "2468", Role.OWNER);
        model.resetFor(new UserSummary(maria.id(), "Maria", maria.roles(), true, true, workflow.versionOf(maria.id())));
        assertThat(model.asksCurrent()).isTrue();
        assertThat(model.asksAsOwner()).isTrue();
        model.nextProperty().set("1111");
        model.repeatProperty().set("1111");

        model.currentProperty().set("2468");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.ownerPin.wrong");

        model.currentProperty().set("1357");
        model.save();
        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.users.get(maria.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("1111")));
    }

    @Test
    void aSecondClickCountsOneWrongPinAndTheWrongPinIsCleared() {
        var held = new HeldBackground();
        ChangePinViewModel slow = model(held);
        slow.currentProperty().set("0000");
        slow.nextProperty().set("1111");
        slow.repeatProperty().set("1111");

        for (int click = 0; click < 5; click++) {
            slow.save();
        }
        assertThat(slow.busyProperty().get()).isTrue();
        held.finishAll();

        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(slow.errorKeyProperty().get()).isEqualTo("access.pin.current.wrong");
        assertThat(slow.currentProperty().get()).isEmpty();
        assertThat(workflow.attempts.lockedUntil(owner.id())).isEmpty();
    }

    @Test
    void someoneWithoutAPinSetsTheFirstOneWithoutACurrentOne() {
        UserAccount oleg = signedInWithoutPin();
        model.setMissing();
        assertThat(model.asksCurrent()).isFalse();
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.savedNoteKey()).isEqualTo("pin.set");
        assertThat(model.accountHasPin()).isTrue();
        assertThat(workflow.users.get(oleg.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("2468")));
    }

    @Test
    void aFirstPinMustBeTypedTwiceAndBeValid() {
        UserAccount oleg = signedInWithoutPin();
        model.setMissing();

        model.save();
        assertThat(model.errorKeyProperty().get()).as("nothing typed").isEqualTo("access.pin.format");

        model.nextProperty().set("2468");
        model.repeatProperty().set("2469");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");

        model.nextProperty().set("24a8");
        model.repeatProperty().set("24a8");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(workflow.users.get(oleg.id()).hasPin()).isFalse();
    }

    @Test
    void someoneWhoHasAPinMeanwhileIsToldToChangeItAndTheMenuLearnsIt() {
        model.setMissing();
        assertThat(model.accountHasPin()).isFalse();
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.setMissing.alreadySet");
        assertThat(model.savedProperty().get())
                .as("the dialog stays open with the hint")
                .isFalse();
        assertThat(model.accountHasPin()).isTrue();
        assertThat(workflow.users.get(owner.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("1357")));
    }

    @Test
    void aFirstPinIsNotSavedForSomeoneWhoSignedInAfterTheDialogOpened() {
        UserAccount oleg = signedInWithoutPin("Oleg");
        model.setMissing();
        UserAccount boris = signedInWithoutPin("Boris");
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.accountHasPin()).isFalse();
        assertThat(workflow.users.get(oleg.id()).hasPin()).isFalse();
        assertThat(workflow.users.get(boris.id()).hasPin()).isFalse();
    }

    @Test
    void aQueuedFirstPinIsDroppedOnceSomeoneElseSignedIn() {
        var held = new HeldBackground();
        var queued = model(held);
        UserAccount oleg = signedInWithoutPin("Oleg");
        queued.setMissing();
        queued.nextProperty().set("2468");
        queued.repeatProperty().set("2468");
        queued.save();
        UserAccount boris = signedInWithoutPin("Boris");

        held.finishAll();

        assertThat(queued.savedProperty().get()).isFalse();
        assertThat(queued.accountHasPin()).isFalse();
        assertThat(workflow.users.get(oleg.id()).hasPin()).isFalse();
        assertThat(workflow.users.get(boris.id()).hasPin()).isFalse();
    }

    private UserAccount signedInWithoutPin() {
        return signedInWithoutPin("Oleg");
    }

    private UserAccount signedInWithoutPin(String name) {
        var person =
                UserAccount.createWithoutPin(UserId.newId(), name, Set.of(Role.MECHANIC), workflow.hasher.hashRandom());
        workflow.users.save(person);
        session.signInByName(person.toActor(), false);
        return person;
    }

    private ChangePinViewModel model(Background background) {
        return new ChangePinViewModel(
                workflow.changeOwnPin, workflow.setMissingOwnPin, workflow.resetPin, background, session);
    }
}
