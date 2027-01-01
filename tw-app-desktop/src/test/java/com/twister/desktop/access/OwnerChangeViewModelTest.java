package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.UserSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OwnerChangeViewModelTest {

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private UserAccount maria;

    @BeforeEach
    void anOwnerIsSignedIn() {
        workflow.signedInAs(workflow.person("Ivan", "1357", Role.OWNER));
        maria = workflow.person("Maria", "2468", Role.OWNER);
    }

    @Test
    void anotherOwnerLeavesAndComesBackWithThePinOfTheOneWhoDoesIt() {
        var leaves = model(true, new DirectBackground());
        leaves.pinProperty().set("2468");
        leaves.submit();
        assertThat(leaves.errorKeyProperty().get()).isEqualTo("access.ownerPin.wrong");
        assertThat(leaves.pinProperty().get()).isEmpty();
        assertThat(leaves.savedProperty().get()).isFalse();

        leaves.pinProperty().set("1357");
        leaves.submit();
        assertThat(leaves.savedProperty().get()).isTrue();
        assertThat(workflow.users.get(maria.id()).active()).isFalse();

        var returns = model(false, new DirectBackground());
        returns.pinProperty().set("1357");
        returns.submit();
        assertThat(returns.savedProperty().get()).isTrue();
        assertThat(workflow.users.get(maria.id()).isActiveOwner()).isTrue();
    }

    @Test
    void aPinThatIsNoneIsExplainedAndNotCounted() {
        var model = model(true, new DirectBackground());
        model.pinProperty().set("13");

        model.submit();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(workflow.users.get(maria.id()).active()).isTrue();
    }

    @Test
    void anUnexpectedFailureLetsTheOwnerTryAgain() {
        var model = model(true, new FailingBackground());
        model.pinProperty().set("1357");

        model.submit();

        assertThat(model.busyProperty().get()).isFalse();
        assertThat(model.savedProperty().get()).isFalse();
    }

    private OwnerChangeViewModel model(boolean active, Background background) {
        var model = new OwnerChangeViewModel(workflow.deactivate, workflow.reactivate, background);
        model.prepare(
                new UserSummary(maria.id(), "Maria", maria.roles(), active, true, workflow.versionOf(maria.id())));
        return model;
    }
}
