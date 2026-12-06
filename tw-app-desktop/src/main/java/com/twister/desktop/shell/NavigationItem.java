package com.twister.desktop.shell;

import com.twister.domain.access.Permission;
import org.kordamp.ikonli.Ikon;

/**
 * An entry of the side menu. Features declare theirs as beans, {@code @Order} gives the position, the first one the
 * signed-in person may open is shown after sign-in. Keys that work from anywhere are {@link ShellAction}s.
 *
 * @param titleKey message key of the text
 * @param screen the {@code @FxView} controller of the screen it opens
 * @param requires the permission the entry needs, {@code null} for everyone
 * @param icon shown before the text, {@code null} for none
 */
public record NavigationItem(String titleKey, Class<?> screen, Permission requires, Ikon icon) {

    /** An entry for everyone, without an icon. */
    public NavigationItem(String titleKey, Class<?> screen) {
        this(titleKey, screen, null, null);
    }

    /** An entry without an icon. */
    public NavigationItem(String titleKey, Class<?> screen, Permission requires) {
        this(titleKey, screen, requires, null);
    }
}
