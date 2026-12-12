package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessNotice;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.UserTile;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignInViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInPrompts prompts = new SignInPrompts(
            workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, new DirectBackground());
    private final SignInViewModel model =
            new SignInViewModel(workflow.signIn, session, prompts, new DirectBackground());

    @Test
    void personSignsInWithTheKeypad() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        workflow.person("Oleg", "1111", Role.MECHANIC);
        model.show(workflow.choices.handle(new SignInChoices()).people());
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
        model.show(List.of(new UserTile(ivan.id(), "Ivan", true, true, Optional.empty())));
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
        var slow = new SignInViewModel(workflow.signIn, session, prompts, held);
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        UserAccount oleg = workflow.person("Oleg", "1111", Role.MECHANIC);
        slow.show(List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));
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

        model.show(List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        assertThat(model.selectedProperty().get().userId()).isEqualTo(anna.id());
    }

    @Test
    void wrongPinIsClearedAndExplained() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        model.pinProperty().set("1357");
        model.submit();

        assertThat(session.signedIn()).isEmpty();
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.pin.wrong");
    }

    @Test
    void fifthWrongPinLocksThePerson() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

        for (int attempt = 0; attempt < 5; attempt++) {
            model.pinProperty().set("1357");
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.locked");
    }

    @Test
    void tooShortPinIsNotSent() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.show(List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty())));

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
        model.show(List.of(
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
