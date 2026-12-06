package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;
import org.junit.jupiter.api.Test;

class NavigationMenuTest {

    private static final NavigationSection WORK = new NavigationSection("work", "navigation.section.work");
    private static final NavigationItem ORDERS = new NavigationItem("work", "navigation.orders", String.class);

    // A plugin may declare a section before its items exist, or have all of them switched off.
    @Test
    void aSectionWithoutItemsIsLeftOut() {
        var reports = new NavigationSection("reports", "navigation.section.reports");
        var menu = new NavigationMenu(List.of(WORK, reports), List.of(ORDERS));

        assertThat(menu.filter(item -> true)).containsExactly(new MenuSection(WORK, List.of(ORDERS)));
    }

    // Fails the start rather than dropping the entry: a typo in a section id would otherwise hide a screen.
    @Test
    void anItemOfAnUnknownSectionStopsTheStart() {
        var lost = new NavigationItem("reports", "navigation.reports", Integer.class);

        assertThatIllegalStateException()
                .isThrownBy(() -> new NavigationMenu(List.of(WORK), List.of(ORDERS, lost)))
                .withMessageContaining("'reports'");
    }

    @Test
    void twoSectionsWithOneIdStopTheStart() {
        var otherWork = new NavigationSection("work", "navigation.section.other");

        assertThatIllegalStateException()
                .isThrownBy(() -> new NavigationMenu(List.of(WORK, otherWork), List.of(ORDERS)))
                .withMessageContaining("'work'");
    }
}
