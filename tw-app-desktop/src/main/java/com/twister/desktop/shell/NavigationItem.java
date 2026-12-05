package com.twister.desktop.shell;

import com.twister.domain.access.Permission;

/**
 * An entry of the side menu. Features declare theirs as beans, {@code @Order} gives the position, the first one the
 * signed-in person may open is shown after sign-in.
 *
 * @param titleKey message key of the text
 * @param screen the {@code @FxView} controller of the screen it opens
 * @param requires the permission the entry needs, {@code null} for everyone
 */
public record NavigationItem(String titleKey, Class<?> screen, Permission requires) {

    /** An entry for everyone. */
    public NavigationItem(String titleKey, Class<?> screen) {
        this(titleKey, screen, null);
    }
}
