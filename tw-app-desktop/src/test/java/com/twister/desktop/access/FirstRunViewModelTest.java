package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Role;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.SignInChoices;
import org.junit.jupiter.api.Test;

class FirstRunViewModelTest {

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final FirstRunViewModel model =
            new FirstRunViewModel(workflow.setUpFirstOwner, session, new DirectBackground());

    @Test
    void ownerIsSetUpAndSignedIn() {
        model.nameProperty().set("Ivan");
        model.pinProperty().set("1357");
        model.pinRepeatProperty().set("1357");

        model.submit();

        assertThat(session.current().displayName()).isEqualTo("Ivan");
        assertThat(session.current().roles()).containsExactly(Role.OWNER);
        assertThat(workflow.choices.handle(new SignInChoices())).hasSize(1);
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.busyProperty().get()).isFalse();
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
