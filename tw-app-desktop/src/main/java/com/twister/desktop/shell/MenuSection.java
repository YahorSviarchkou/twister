package com.twister.desktop.shell;

import java.util.List;

/** A section of the side menu with its items in menu order. */
public record MenuSection(NavigationSection section, List<NavigationItem> items) {

    public MenuSection {
        items = List.copyOf(items);
    }
}
