package com.twister.desktop.shell;

import com.twister.domain.access.Permission;
import java.util.Objects;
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
 * @param requires the permission the entry needs, {@code null} for everyone
 * @param icon shown before the text, {@code null} for none
 */
public record NavigationItem(String section, String titleKey, Class<?> screen, Permission requires, Ikon icon) {

    public NavigationItem {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(titleKey, "titleKey");
        Objects.requireNonNull(screen, "screen");
    }

    /** An entry for everyone, without an icon. */
    public NavigationItem(String section, String titleKey, Class<?> screen) {
        this(section, titleKey, screen, null, null);
    }

    /** An entry without an icon. */
    public NavigationItem(String section, String titleKey, Class<?> screen, Permission requires) {
        this(section, titleKey, screen, requires, null);
    }
}
