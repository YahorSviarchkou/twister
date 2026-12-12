package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.UserSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UsersViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final UsersViewModel model = new UsersViewModel(
            workflow.listUsers, workflow.deactivate, workflow.reactivate, session, modes, new DirectBackground());
    private UserAccount owner;
    private UserAccount anna;

    @BeforeEach
    void ownerIsSignedIn() {
        owner = workflow.person("Ivan", "1357", Role.OWNER);
        anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        session.signIn(owner.toActor());
    }

    @Test
    void theManagerResetsThePinsOfOthersOnly() {
        model.load();
        assertThat(model.mayResetSelectedPin().get()).isFalse();

        model.selectedProperty().set(model.users().getFirst());
        assertThat(model.mayResetSelectedPin().get()).as("Anna").isTrue();
        model.selectedProperty().set(model.users().getLast());
        assertThat(model.mayResetSelectedPin().get()).as("oneself").isFalse();
    }

    @Test
    void listsTheStaff() {
        model.load();

        assertThat(model.users()).extracting(UserSummary::displayName).containsExactly("Anna", "Ivan");
        assertThat(model.nothingSelected().get()).isTrue();
    }

    @Test
    void personWhoLeftComesBackAndStaysSelected() {
        model.load();
        model.selectedProperty().set(model.users().getFirst());

        model.deactivateSelected();

        assertThat(model.doneKeyProperty().get()).isEqualTo("users.saved");
        assertThat(model.selectedProperty().get().userId()).isEqualTo(anna.id());
        assertThat(model.selectedIsActive().get()).isFalse();
        assertThat(workflow.users.get(anna.id()).active()).isFalse();

        model.reactivateSelected();

        assertThat(model.selectedIsActive().get()).isTrue();
        assertThat(workflow.users.get(anna.id()).active()).isTrue();
    }

    @Test
    void ownerCannotLetThemselvesGo() {
        model.load();
        model.selectedProperty().set(model.users().getLast());

        model.deactivateSelected();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.self");
        assertThat(workflow.users.get(owner.id()).active()).isTrue();
    }

    @Test
    void othersCannotSeeTheStaff() {
        session.signIn(anna.toActor());

        model.load();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(model.users()).isEmpty();
    }

    @Test
    void actionsNeedAFittingSelection() {
        model.load();

        model.deactivateSelected();
        model.reactivateSelected();
        model.selectedProperty().set(model.users().getFirst());
        model.reactivateSelected();

        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(workflow.users.get(anna.id()).version()).isEqualTo(1);
    }

    @Test
    void showsWhilePinSignInIsOffAndOffersTheWayBack() {
        model.load();
        assertThat(model.pinSignInOff().get()).isFalse();
        assertThat(model.switchTarget()).isEqualTo(SignInMode.NAME_PICK);

        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        model.load();

        assertThat(model.pinSignInOff().get()).isTrue();
        assertThat(model.switchTarget()).isEqualTo(SignInMode.PIN);
    }
}
