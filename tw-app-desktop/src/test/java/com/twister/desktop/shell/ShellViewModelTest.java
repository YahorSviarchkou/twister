package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.access.UserTile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.junit.jupiter.api.Test;

class ShellViewModelTest {

    private static final NavigationItem HOME = new NavigationItem("navigation.home", String.class);
    private static final NavigationItem USERS =
            new NavigationItem("navigation.users", Integer.class, Permission.USERS_MANAGE);
    private static final ShellAction NEW_ORDER = new ShellAction(
            new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN), Permission.ORDER_ACCEPT, () -> {});
    private static final ShellAction HELP = new ShellAction(new KeyCodeCombination(KeyCode.F1), null, () -> {});

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private final ShellViewModel model = new ShellViewModel(
            List.of(HOME, USERS),
            List.of(NEW_ORDER, HELP),
            new RolePermissions(),
            workflow.choices,
            new DirectBackground());

    @Test
    void menuShowsOnlyWhatThePersonMayOpen() {
        var owner = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));
        var mechanic = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.menuFor(owner)).containsExactly(HOME, USERS);
        assertThat(model.menuFor(mechanic)).containsExactly(HOME);
    }

    @Test
    void keysWorkOnlyForThoseTheirActionsAllow() {
        var owner = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.actionsFor(owner)).containsExactly(NEW_ORDER, HELP);
        assertThat(model.actionsFor(anna)).containsExactly(NEW_ORDER, HELP);
        // Oleg takes the PC over from Anna: her new order key goes with her.
        assertThat(model.switchesTo(anna)).isTrue();
        assertThat(model.switchesTo(oleg)).isTrue();
        assertThat(model.actionsFor(oleg)).containsExactly(HELP);
    }

    @Test
    void anotherPersonStartsFromTheFirstScreen() {
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.switchesTo(anna)).isTrue();
        // Anna signs in again after the idle lock and finds her screen as she left it.
        assertThat(model.switchesTo(anna)).isFalse();
        assertThat(model.switchesTo(oleg)).isTrue();
    }

    @Test
    void offersThePeopleToSignInAs() {
        List<List<UserTile>> shown = new ArrayList<>();
        model.loadSignInChoices(shown::add);
        var anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.loadSignInChoices(shown::add);

        assertThat(shown).containsExactly(List.of(), List.of(new UserTile(anna.id(), "Anna")));
    }
}
