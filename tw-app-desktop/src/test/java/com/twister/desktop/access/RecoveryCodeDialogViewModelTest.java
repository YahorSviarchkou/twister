package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.FirstOwner;
import com.twister.workflow.access.SetUpFirstOwner;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecoveryCodeDialogViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final FakeClipboard clipboard = new FakeClipboard();
    private final RecoveryCodeDialogViewModel model =
            new RecoveryCodeDialogViewModel(workflow.confirmCode, new DirectBackground(), clipboard);

    @Test
    void theOwnerConfirmsTheCodeIsSaved() {
        FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        session.signIn(owner.actor());
        model.show(owner.actor().userId(), owner.code());

        assertThat(model.codeProperty().get())
                .isEqualTo(owner.code().formatted())
                .hasSize(9);
        model.confirm();

        assertThat(model.confirmedProperty().get()).isTrue();
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(workflow.users.get(owner.actor().userId()).hasSavedRecoveryCode())
                .isTrue();
    }

    @Test
    void aCodeShownToOneOwnerIsNotConfirmedForAnother() {
        FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        model.show(owner.actor().userId(), owner.code());
        var oleg = workflow.person("Oleg", "1357", Role.OWNER);
        session.signIn(oleg.toActor());

        model.confirm();

        assertThat(model.confirmedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.notSignedIn");
        assertThat(workflow.users.get(owner.actor().userId()).hasSavedRecoveryCode())
                .isFalse();
    }

    @Test
    void aClosedWindowForgetsTheCodeAndConfirmsNothing() {
        FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        session.signIn(owner.actor());
        model.show(owner.actor().userId(), owner.code());

        model.forget();
        model.confirm();

        assertThat(model.codeProperty().get()).isEmpty();
        assertThat(model.confirmedProperty().get()).isFalse();
        assertThat(workflow.users.get(owner.actor().userId()).hasSavedRecoveryCode())
                .isFalse();
    }

    @Test
    void anUnexpectedFailureLetsTheOwnerTryAgain() {
        FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        session.signIn(owner.actor());
        var failing = new RecoveryCodeDialogViewModel(workflow.confirmCode, new FailingBackground());
        failing.show(owner.actor().userId(), owner.code());

        failing.confirm();

        assertThat(failing.busyProperty().get()).isFalse();
        assertThat(failing.confirmedProperty().get()).isFalse();
    }

    @Test
    void aRefusalIsShownAndTheWindowStays() {
        var oleg = workflow.person("Oleg", "1357", Role.MECHANIC);
        session.signIn(oleg.toActor());
        model.show(oleg.id(), new RecoveryCode("2345ABCD"));

        model.confirm();

        assertThat(model.confirmedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.recovery.none");
        assertThat(model.busyProperty().get()).isFalse();
    }

    @Test
    void copyPutsExactlyTheShownCodeOnTheClipboardAndConfirmsIt() {
        model.show(new UserId(UUID.randomUUID()), new RecoveryCode("2345ABCD"));

        model.copy();

        assertThat(clipboard.text).isEqualTo("2345-ABCD");
        assertThat(model.copiedProperty().get()).isTrue();
        model.hideCopied();
        assertThat(model.copiedProperty().get()).isFalse();
    }

    @Test
    void closingClearsTheClipboardWhileItStillHoldsTheCode() {
        model.show(new UserId(UUID.randomUUID()), new RecoveryCode("2345ABCD"));
        model.copy();

        model.forget();

        assertThat(clipboard.text).isNull();
        assertThat(model.copiedProperty().get()).isFalse();
    }

    @Test
    void closingLeavesWhateverElseWasCopiedLater() {
        model.show(new UserId(UUID.randomUUID()), new RecoveryCode("2345ABCD"));
        model.copy();
        clipboard.put("order 2345-ABCD");

        model.forget();

        assertThat(clipboard.text).isEqualTo("order 2345-ABCD");
    }

    @Test
    void closingClearsTheCodeCopiedFromTheFieldToo() {
        model.show(new UserId(UUID.randomUUID()), new RecoveryCode("2345ABCD"));
        clipboard.put("2345-ABCD");

        model.forget();
        model.copy();

        assertThat(clipboard.text)
                .as("cleared, and a forgotten code is not copied")
                .isNull();
    }

    @Test
    void aFailingClipboardStillLetsTheWindowForgetTheCode() {
        var failing =
                new RecoveryCodeDialogViewModel(workflow.confirmCode, new DirectBackground(), new BrokenClipboard());
        failing.show(new UserId(UUID.randomUUID()), new RecoveryCode("2345ABCD"));

        failing.forget();
        failing.confirm();

        assertThat(failing.codeProperty().get()).isEmpty();
        assertThat(failing.copiedProperty().get()).isFalse();
        assertThat(failing.confirmedProperty().get())
                .as("nothing left to confirm")
                .isFalse();
    }

    /** A clipboard another program holds locked. */
    private static final class BrokenClipboard implements CodeClipboard {

        @Override
        public String text() {
            throw new IllegalStateException("clipboard busy");
        }

        @Override
        public void put(String newText) {
            throw new IllegalStateException("clipboard busy");
        }

        @Override
        public void clear() {
            throw new IllegalStateException("clipboard busy");
        }
    }

    /** The clipboard as the dialog sees it: plain text or nothing. */
    private static final class FakeClipboard implements CodeClipboard {

        private String text;

        @Override
        public String text() {
            return text;
        }

        @Override
        public void put(String newText) {
            text = newText;
        }

        @Override
        public void clear() {
            text = null;
        }
    }
}
