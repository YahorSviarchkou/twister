package com.twister.desktop.shell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * The whole side menu: the {@link NavigationSection} beans in their order, those at the top before those pinned to the
 * bottom, each with the {@link NavigationItem} beans that name it, in theirs. Built once when the app starts, so an item naming a section nobody declared, or two
 * sections with one id, stop the start instead of an entry silently missing from the menu.
 */
@Component
public class NavigationMenu {

    private final List<MenuSection> sections;

    /**
     * @param sections in menu order
     * @param items in menu order; the order of items of different sections does not matter
     * @throws IllegalStateException if two sections share an id or an item names an unknown section
     */
    public NavigationMenu(List<NavigationSection> sections, List<NavigationItem> items) {
        Map<String, List<NavigationItem>> bySection = new LinkedHashMap<>();
        for (NavigationSection section : sections) {
            if (bySection.putIfAbsent(section.id(), new ArrayList<>()) != null) {
                throw new IllegalStateException("Two navigation sections have the id '" + section.id() + "'");
            }
        }
        for (NavigationItem item : items) {
            List<NavigationItem> sectionItems = bySection.get(item.section());
            if (sectionItems == null) {
                throw new IllegalStateException("Navigation item '" + item.titleKey() + "' names the section '"
                        + item.section() + "', which no NavigationSection bean declares");
            }
            sectionItems.add(item);
        }
        // Sorted by placement only, which is stable: within a placement the sections keep their @Order.
        this.sections = sections.stream()
                .sorted(Comparator.comparing(NavigationSection::placement))
                .map(section -> new MenuSection(section, bySection.get(section.id())))
                .toList();
    }

    /** The sections with the items that pass the filter, in menu order; a section left without items is omitted. */
    public List<MenuSection> filter(Predicate<NavigationItem> allowed) {
        return sections.stream()
                .map(section -> new MenuSection(
                        section.section(),
                        section.items().stream().filter(allowed).toList()))
                .filter(section -> !section.items().isEmpty())
                .toList();
    }
}
