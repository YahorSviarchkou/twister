package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Pin;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.FirstOwner;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SignIn;
import com.twister.workflow.access.SignInResult;
import org.junit.jupiter.api.Test;

class RecoveryDialogViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInPrompts prompts = new SignInPrompts(
            workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, new DirectBackground());
    private final RecoveryDialogViewModel model =
            new RecoveryDialogViewModel(workflow.recover, session, prompts, new DirectBackground());
    private final FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));

    @Test
    void theFieldShowsTheCodeAsItWillBeChecked() {
        assertThat(RecoveryDialogViewModel.display("ab")).isEqualTo("AB");
        assertThat(RecoveryDialogViewModel.display("abcd")).isEqualTo("ABCD");
        assertThat(RecoveryDialogViewModel.display("abcd-e")).isEqualTo("ABCD-E");
        assertThat(RecoveryDialogViewModel.display(" фыва пр ")).isEqualTo("ASDF-GH");
    }

    @Test
    void theOwnerSetsANewPinIsSignedInAndSeesTheNewCodeFirst() {
        model.prepare(owner.actor().userId());
        model.codeProperty()
                .set(RecoveryDialogViewModel.display(owner.code().value().toLowerCase()));
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        model.submit();

        assertThat(model.recoveredProperty().get()).isTrue();
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.codeProperty().get()).isEmpty();
        assertThat(session.current().userId()).isEqualTo(owner.actor().userId());
        assertThat(prompts.showsCodeFirst(session.current())).isTrue();
        assertThat(workflow.signIn.handle(new SignIn(owner.actor().userId(), new Pin("2468"))))
                .isInstanceOf(SignInResult.SignedIn.class);
    }

    @Test
    void aWrongCodeIsExplained() {
        model.prepare(owner.actor().userId());
        model.codeProperty().set(otherCode());
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("recovery.code.wrong");
        assertThat(model.recoveredProperty().get()).isFalse();
        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void fiveWrongCodesLockTheOwner() {
        model.prepare(owner.actor().userId());
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        for (int attempt = 0; attempt < 5; attempt++) {
            model.codeProperty().set(otherCode());
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("recovery.locked");
    }

    @Test
    void aMalformedCodeIsNotSentAndNotCounted() {
        model.prepare(owner.actor().userId());
        model.nextProperty().set("2468");
        model.repeatProperty().set("2468");

        for (int attempt = 0; attempt < 5; attempt++) {
            model.codeProperty().set("ABC1");
            model.submit();
        }

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.recovery.code.format");
        assertThat(workflow.attempts.lockedUntil(owner.actor().userId())).isEmpty();
    }

    @Test
    void theNewPinsMustMatchAndBeValid() {
        model.prepare(owner.actor().userId());
        model.codeProperty().set(owner.code().formatted());
        model.nextProperty().set("2468");
        model.repeatProperty().set("2469");

        model.submit();
        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");

        model.nextProperty().set("24");
        model.repeatProperty().set("24");
        model.submit();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(session.signedIn()).isEmpty();
    }

    private String otherCode() {
        return owner.code().value().startsWith("2") ? "3333-3333" : "2222-2222";
    }
}
