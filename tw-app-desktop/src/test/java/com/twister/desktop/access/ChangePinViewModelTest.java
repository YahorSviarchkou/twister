package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.access.AccessTestWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChangePinViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final ChangePinViewModel model =
            new ChangePinViewModel(workflow.changeOwnPin, workflow.resetPin, new DirectBackground());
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
        model.resetFor(anna.id());
        assertThat(model.asksCurrent()).isFalse();
        model.nextProperty().set("1111");
        model.repeatProperty().set("1111");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.users.get(anna.id()).pinHash()).isEqualTo(workflow.hasher.hash(new Pin("1111")));
    }
}
