package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Pin;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.FirstOwner;
import com.twister.workflow.access.RecoverWithCode;
import com.twister.workflow.access.RecoveryResult;
import com.twister.workflow.access.SetUpFirstOwner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NewRecoveryCodeViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final NewRecoveryCodeViewModel model =
            new NewRecoveryCodeViewModel(workflow.issueCode, session, new DirectBackground());
    private FirstOwner owner;

    @BeforeEach
    void signIn() {
        owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        session.signIn(owner.actor());
    }

    @Test
    void theOwnersPinIssuesANewCodeAndTheOldOneStopsWorking() {
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.issuedProperty().get()).isTrue();
        assertThat(model.issued()).isNotNull().isNotEqualTo(owner.code());
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(workflow.recover.handle(
                        new RecoverWithCode(owner.actor().userId(), owner.code().value(), new Pin("2468"))))
                .isInstanceOf(RecoveryResult.WrongCode.class);
    }

    @Test
    void aCodeIssuedAfterALockIsNotKept() {
        var held = new HeldBackground();
        var slow = new NewRecoveryCodeViewModel(workflow.issueCode, session, held);
        slow.pinProperty().set("1357");
        slow.submit();

        session.lock();
        session.signIn(owner.actor());
        held.finishAll();

        assertThat(slow.issued()).isNull();
        assertThat(slow.issuedProperty().get()).isFalse();
        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(workflow.users.get(owner.actor().userId()).recoveryCode())
                .as("the queued request did not run")
                .contains(workflow.recoveryHasher.hash(owner.code()));
    }

    @Test
    void anUnexpectedFailureLetsTheOwnerTryAgain() {
        var failing = new NewRecoveryCodeViewModel(workflow.issueCode, session, new FailingBackground());
        failing.pinProperty().set("1357");

        failing.submit();

        assertThat(failing.busyProperty().get()).isFalse();
    }

    @Test
    void aWrongPinIsClearedAndExplained() {
        model.pinProperty().set("2468");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.pin.wrong");
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(model.issued()).isNull();
    }

    @Test
    void fiveWrongPinsLockTheOwner() {
        for (int attempt = 0; attempt < 5; attempt++) {
            model.pinProperty().set("2468");
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("signIn.locked");
    }

    @Test
    void aMalformedPinIsNotSent() {
        model.pinProperty().set("12");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(model.pinProperty().get()).isEqualTo("12");
    }
}
