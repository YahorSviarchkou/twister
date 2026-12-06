package com.twister.desktop.shell;

import com.twister.domain.access.Permission;
import java.util.Objects;
import javafx.scene.input.KeyCombination;

/**
 * Keys that work on every screen of the shell, such as Ctrl+N for a new order. Features declare theirs as beans, as
 * they do {@link NavigationItem}s; the shell answers the keys only for a signed-in person the permission allows, and
 * checks again whenever someone else signs in.
 *
 * @param shortcut the keys
 * @param requires the permission the action needs, {@code null} for everyone
 * @param action what the keys do, run on the FX thread; it decides itself what happens if its screen is already shown
 */
// TODO(discuss): ADR 0004 names nav.item as the future contribution for menu entries; should shell actions (global
// shortcuts) be recorded there as a contribution of their own, or grow into commands with a title for a palette?
public record ShellAction(KeyCombination shortcut, Permission requires, Runnable action) {

    public ShellAction {
        Objects.requireNonNull(shortcut, "shortcut");
        Objects.requireNonNull(action, "action");
    }
}
