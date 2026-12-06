package com.twister.desktop.shell;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Actor;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.SignInChoicesHandler;
import com.twister.workflow.access.UserTile;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * What the main window shows for the person at the PC: the menu entries they may open, the keys that work for them on
 * every screen, and while the app is locked, the people to sign in as.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ShellViewModel {

    private final NavigationMenu menu;
    private final List<ShellAction> actions;
    private final AccessPolicy access;
    private final SignInChoicesHandler choices;
    private final Background background;
    private UserId lastSignedIn;

    public ShellViewModel(
            NavigationMenu menu,
            List<ShellAction> actions,
            AccessPolicy access,
            SignInChoicesHandler choices,
            Background background) {
        this.menu = menu;
        this.actions = actions;
        this.access = access;
        this.choices = choices;
        this.background = background;
    }

    /**
     * The sections of the menu with the entries this person may open, in menu order; sections with none are left out.
     * The first entry of the first section is the screen a person starts on.
     */
    public List<MenuSection> menuFor(Actor actor) {
        return menu.filter(item -> item.requires() == null || access.allows(actor, item.requires()));
    }

    /** The keys this person may use from any screen. */
    public List<ShellAction> actionsFor(Actor actor) {
        return actions.stream()
                .filter(action -> action.requires() == null || access.allows(actor, action.requires()))
                .toList();
    }

    /**
     * Notes who signed in.
     *
     * @return true if it is someone else than last time, so the screen of the previous person must not stay open
     */
    public boolean switchesTo(Actor actor) {
        boolean someoneElse = !actor.userId().equals(lastSignedIn);
        lastSignedIn = actor.userId();
        return someoneElse;
    }

    /** Loads the people to sign in as; none means the owner sets up first. */
    public void loadSignInChoices(Consumer<List<UserTile>> show) {
        background.run(() -> choices.handle(new SignInChoices()), show, refused -> show.accept(List.of()));
    }
}
