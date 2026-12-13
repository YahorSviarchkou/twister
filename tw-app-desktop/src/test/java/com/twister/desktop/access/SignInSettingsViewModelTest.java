package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignInSettingsViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final SignInSettingsViewModel model =
            new SignInSettingsViewModel(modes, new RolePermissions(), session, new DirectBackground());
    private UserAccount owner;

    @BeforeEach
    void ownerIsSignedIn() {
        owner = workflow.person("Ivan", "1357", Role.OWNER);
        session.signIn(owner.toActor());
    }

    @Test
    void showsTheStoredModeAndOffersTheOther() {
        model.load();
        assertThat(model.pinSignInOff().get()).isFalse();
        assertThat(model.switchTarget()).isEqualTo(SignInMode.NAME_PICK);

        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        model.load();

        assertThat(model.pinSignInOff().get()).isTrue();
        assertThat(model.switchTarget()).isEqualTo(SignInMode.PIN);
    }

    // The section reads the mode the dialog leaves behind, without loading again.
    @Test
    void theSwitchInTheDialogShowsAtOnce() {
        model.load();
        var dialog = new SignInModeViewModel(
                workflow.changeSignInMode,
                workflow.listUsers,
                workflow.peopleWithoutPin,
                modes,
                session,
                new DirectBackground());
        dialog.prepare(model.switchTarget());
        dialog.pinProperty().set("1357");

        dialog.submit();

        assertThat(dialog.doneProperty().get()).isTrue();
        assertThat(model.pinSignInOff().get()).isTrue();
        assertThat(model.switchTarget()).isEqualTo(SignInMode.PIN);
    }

    @Test
    void showsOnlyForWhoeverManagesTheStaff() {
        model.load();
        assertThat(model.allowedProperty().get()).as("owner").isTrue();

        session.signIn(workflow.person("Anna", "2468", Role.FRONT_DESK).toActor());
        model.load();
        assertThat(model.allowedProperty().get()).as("front desk").isFalse();
    }
}
