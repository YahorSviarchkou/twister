package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.FirstOwner;
import com.twister.workflow.access.SetUpFirstOwner;
import org.junit.jupiter.api.Test;

class RecoveryCodeDialogViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final RecoveryCodeDialogViewModel model =
            new RecoveryCodeDialogViewModel(workflow.confirmCode, new DirectBackground());

    @Test
    void theOwnerConfirmsTheCodeIsWrittenDown() {
        FirstOwner owner = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));
        session.signIn(owner.actor());
        model.show(owner.code());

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
    void aRefusalIsShownAndTheWindowStays() {
        var oleg = workflow.person("Oleg", "1357", Role.MECHANIC);
        session.signIn(oleg.toActor());

        model.confirm();

        assertThat(model.confirmedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isNotNull();
        assertThat(model.busyProperty().get()).isFalse();
    }
}
