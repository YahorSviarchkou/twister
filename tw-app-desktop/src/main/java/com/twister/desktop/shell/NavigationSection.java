package com.twister.desktop.shell;

import java.util.Objects;

/**
 * A captioned group of the side menu. Sections are beans like the {@link NavigationItem}s, {@code @Order} gives their
 * position among the sections of their {@link Placement}; a feature may declare a section of its own or put its items
 * into an existing one by its id. The shell declares the app-wide ones in {@link ShellNavigationConfiguration}
 * (tw-docs/adr/0004).
 *
 * @param id what items name to join the section, unique among the sections
 * @param titleKey message key of the caption
 * @param placement where the side menu shows it
 */
public record NavigationSection(String id, String titleKey, Placement placement) {

    /** Daily work: orders and customers. */
    public static final String WORK = "work";

    /** What the work picks from: the price list and the spares. */
    public static final String CATALOGUES = "catalogues";

    /** The owner's settings: staff and workshop. */
    public static final String ADMINISTRATION = "administration";

    /** Where a section sits in the side menu. */
    public enum Placement {
        /** Below the brand; these sections scroll when the window is too low. */
        TOP,
        /** Pinned above the person's block at the bottom, always in sight; the free space lies between. */
        BOTTOM
    }

    public NavigationSection {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(titleKey, "titleKey");
        Objects.requireNonNull(placement, "placement");
    }

    /** A section at the {@linkplain Placement#TOP top}. */
    public NavigationSection(String id, String titleKey) {
        this(id, titleKey, Placement.TOP);
    }
}
