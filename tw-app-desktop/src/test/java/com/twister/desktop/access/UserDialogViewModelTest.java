package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.UpdateUser;
import com.twister.workflow.access.UserSummary;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserDialogViewModelTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final UserDialogViewModel model =
            new UserDialogViewModel(workflow.createUser, workflow.updateUser, modes, new DirectBackground());

    @BeforeEach
    void ownerIsSignedIn() {
        session.signIn(workflow.person("Ivan", "1357", Role.OWNER).toActor());
    }

    @Test
    void tracksMissingFieldsInFormOrder() {
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly(
                        "userDialog.name",
                        "userDialog.roles",
                        "userDialog.required.pin",
                        "userDialog.required.pinRepeat");

        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);
        model.pinProperty().set("2468");
        assertThat(model.missingFieldsProperty().getValue()).containsExactly("userDialog.required.pinRepeat");

        model.pinRepeatProperty().set("2468");
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void addsAPersonWithRolesAndAFirstPin() {
        assertThat(model.isNew()).isTrue();
        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);
        model.roleProperty(Role.MECHANIC).set(true);
        model.pinProperty().set("2468");
        model.pinRepeatProperty().set("2468");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.users.all())
                .filteredOn(account -> account.displayName().equals("Anna"))
                .singleElement()
                .satisfies(anna -> {
                    assertThat(anna.roles()).containsExactlyInAnyOrder(Role.FRONT_DESK, Role.MECHANIC);
                    assertThat(anna.pinHash()).isEqualTo(workflow.hasher.hash(new Pin("2468")));
                });
    }

    @Test
    void newPersonNeedsMatchingPins() {
        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);
        model.pinProperty().set("2468");
        model.pinRepeatProperty().set("2469");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("pin.mismatch");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void newPersonNeedsAValidPin() {
        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
    }

    @Test
    void newPersonNeedsARole() {
        model.nameProperty().set("Anna");
        model.pinProperty().set("2468");
        model.pinRepeatProperty().set("2468");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.user.roles.empty");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void editsNameAndRolesWithoutAPin() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.edit(new UserSummary(anna.id(), "Anna", anna.roles(), true, true, workflow.versionOf(anna.id())));
        assertThat(model.isNew()).isFalse();
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
        assertThat(model.roleProperty(Role.FRONT_DESK).get()).isTrue();

        model.nameProperty().set("Anna K.");
        model.roleProperty(Role.FRONT_DESK).set(false);
        model.roleProperty(Role.MECHANIC).set(true);
        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        UserAccount stored = workflow.users.get(anna.id());
        assertThat(stored.displayName()).isEqualTo("Anna K.");
        assertThat(stored.roles()).containsExactly(Role.MECHANIC);
    }

    @Test
    void makingSomebodyAnOwnerNeedsThePinOfTheOwner() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.edit(new UserSummary(anna.id(), "Anna", anna.roles(), true, true, workflow.versionOf(anna.id())));
        assertThat(model.ownerPinRequired().get()).isFalse();

        model.roleProperty(Role.OWNER).set(true);
        assertThat(model.ownerPinRequired().get()).isTrue();
        assertThat(model.missingFieldsProperty().getValue()).containsExactly("userDialog.required.ownerPin");

        model.ownerPinProperty().set("2468");
        model.save();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.ownerPin.wrong");
        assertThat(model.ownerPinProperty().get()).isEmpty();
        assertThat(workflow.users.get(anna.id()).roles()).containsExactly(Role.FRONT_DESK);

        model.ownerPinProperty().set("1357");
        model.save();
        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.users.get(anna.id()).isActiveOwner()).isTrue();
    }

    @Test
    void someoneWithoutAPinIsSentToSetOneBeforeBecomingAnOwner() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        modes.refresh();
        var anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.FRONT_DESK), null));
        model.edit(new UserSummary(anna, "Anna", Set.of(Role.FRONT_DESK), true, true, workflow.versionOf(anna)));
        model.roleProperty(Role.OWNER).set(true);
        model.ownerPinProperty().set("1357");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("userDialog.ownerNeedsPin");
    }

    @Test
    void aSecondClickAddsThePersonOnce() {
        var held = new HeldBackground();
        var slow = new UserDialogViewModel(workflow.createUser, workflow.updateUser, modes, held);
        slow.nameProperty().set("Anna");
        slow.roleProperty(Role.FRONT_DESK).set(true);
        slow.pinProperty().set("2468");
        slow.pinRepeatProperty().set("2468");

        slow.save();
        slow.save();
        held.finishAll();

        assertThat(slow.errorKeyProperty().get()).isNull();
        assertThat(slow.savedProperty().get()).isTrue();
        assertThat(workflow.users.all()).hasSize(2);
    }

    @Test
    void anOwnerStaysOneWithoutThePin() {
        UserAccount maria = workflow.person("Maria", "2468", Role.OWNER);
        model.edit(new UserSummary(maria.id(), "Maria", maria.roles(), true, true, workflow.versionOf(maria.id())));
        assertThat(model.ownerPinRequired().get()).isFalse();

        model.roleProperty(Role.OWNER).set(false);

        assertThat(model.ownerPinRequired().get()).isTrue();
    }

    @Test
    void inNamePickModeAPersonWhoIsNotAnOwnerNeedsNoPin() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        modes.refresh();
        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);
        assertThat(model.pinOptional().get()).isTrue();
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();

        model.roleProperty(Role.OWNER).set(true);
        assertThat(model.pinOptional().get()).isFalse();
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly(
                        "userDialog.required.pin", "userDialog.required.pinRepeat", "userDialog.required.ownerPin");
        model.roleProperty(Role.OWNER).set(false);
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.users.all())
                .filteredOn(account -> account.displayName().equals("Anna"))
                .singleElement()
                .satisfies(anna -> assertThat(anna.hasPin()).isFalse());
    }

    @Test
    void anOwnerNeedsAPinInEitherMode() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        modes.refresh();
        model.nameProperty().set("Olga");
        model.roleProperty(Role.OWNER).set(true);
        assertThat(model.pinOptional().get()).isFalse();

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.owner.pinRequired");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void inPinModeEveryNewPersonNeedsAPin() {
        model.nameProperty().set("Anna");
        model.roleProperty(Role.FRONT_DESK).set(true);
        assertThat(model.pinOptional().get()).isFalse();

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.pin.format");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void anOutdatedRowIsRefusedAndTheDialogStays() {
        UserAccount anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        var row = new UserSummary(anna.id(), "Anna", anna.roles(), true, true, workflow.versionOf(anna.id()));
        workflow.updateUser.handle(new UpdateUser(anna.id(), row.version(), "Anna", Set.of(Role.MECHANIC)));

        model.edit(row);
        model.nameProperty().set("Anna K.");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("user.stale");
        assertThat(model.savedProperty().get()).isFalse();
        assertThat(workflow.users.get(anna.id()).roles()).containsExactly(Role.MECHANIC);
    }
}
