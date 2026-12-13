package com.twister.desktop.shell;

import com.twister.domain.access.Permission;
import java.util.Objects;
import java.util.Set;
import org.kordamp.ikonli.Ikon;

/**
 * An entry of the side menu. Features declare theirs as beans in a {@link NavigationSection}; {@code @Order} gives the
 * position among the items of that section, and the first item the signed-in person may open is shown after sign-in.
 * The app does not start when an item names a section nobody declared ({@link NavigationMenu}). Keys that work from
 * anywhere are {@link ShellAction}s.
 *
 * @param section the {@link NavigationSection#id() id} of the section it belongs to
 * @param titleKey message key of the text
 * @param screen the {@code @FxView} controller of the screen it opens
 * @param requires the permissions of which the entry needs any one, empty for everyone: a screen of several sections
 *     opens for whoever may use one of them and hides the others
 * @param icon shown before the text, {@code null} for none
 */
public record NavigationItem(String section, String titleKey, Class<?> screen, Set<Permission> requires, Ikon icon) {

    public NavigationItem {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(titleKey, "titleKey");
        Objects.requireNonNull(screen, "screen");
        requires = Set.copyOf(requires);
    }

    /** An entry for everyone, without an icon. */
    public NavigationItem(String section, String titleKey, Class<?> screen) {
        this(section, titleKey, screen, Set.of(), null);
    }

    /** An entry that needs one permission, {@code null} for everyone, without an icon. */
    public NavigationItem(String section, String titleKey, Class<?> screen, Permission requires) {
        this(section, titleKey, screen, requires, null);
    }

    /** An entry that needs one permission, {@code null} for everyone. */
    public NavigationItem(String section, String titleKey, Class<?> screen, Permission requires, Ikon icon) {
        this(section, titleKey, screen, requires == null ? Set.of() : Set.of(requires), icon);
    }
}
