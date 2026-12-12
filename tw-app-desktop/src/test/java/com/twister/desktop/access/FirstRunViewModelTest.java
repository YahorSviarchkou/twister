package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Role;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.SignInChoices;
import org.junit.jupiter.api.Test;

class FirstRunViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInPrompts prompts = new SignInPrompts(
            workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, new DirectBackground());
    private final FirstRunViewModel model =
            new FirstRunViewModel(workflow.setUpFirstOwner, session, prompts, new DirectBackground());

    @Test
    void ownerIsSetUpAndSignedInAndSeesTheRecoveryCodeFirst() {
        model.nameProperty().set("Ivan");
        model.pinProperty().set("1357");
        model.pinRepeatProperty().set("1357");

        model.submit();

        assertThat(session.current().displayName()).isEqualTo("Ivan");
        assertThat(session.current().roles()).containsExactly(Role.OWNER);
        assertThat(workflow.choices.handle(new SignInChoices()).people()).hasSize(1);
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.busyProperty().get()).isFalse();
        assertThat(model.pinProperty().get()).isEmpty();
        assertThat(prompts.showsCodeFirst(session.current())).isTrue();
    }

    @Test
    void pinsMustMatch() {
        model.nameProperty().set("Ivan");
        model.pinProperty().set("1357");
        model.pinRepeatProperty().set("1375");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");
        assertThat(session.signedIn()).isEmpty();
    }

    @Test
    void pinMustBeFourToSixDigits() {
        model.nameProperty().set("Ivan");
        model.pinProperty().set("13");
        model.pinRepeatProperty().set("13");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
    }

    @Test
    void ruleOfTheUseCaseIsShown() {
        workflow.person("Ivan", "1357", Role.OWNER);
        model.nameProperty().set("Mallory");
        model.pinProperty().set("0000");
        model.pinRepeatProperty().set("0000");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.setup.done");
        assertThat(session.signedIn()).isEmpty();
        assertThat(model.busyProperty().get()).isFalse();
    }
}
