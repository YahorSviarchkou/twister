package com.twister.desktop.shared.ui;

import java.util.Locale;

/**
 * The colour families of statuses from UI design v1 (tw-docs/notes/2026-11-15-ui-design-v1.md). A family gives the
 * meaning, not a particular status, so orders, tasks and work items share them.
 */
public enum StatusFamily {
    /** Created, not started. */
    NEUTRAL,
    /** Work is going on. */
    BLUE,
    /** Being inspected, nothing decided yet. */
    VIOLET,
    /** Waiting for someone outside the workshop. */
    AMBER,
    /** Done, the next step can follow. */
    GREEN,
    /** Archived, nothing changes any more. */
    GRAPHITE,
    /** Refused or cancelled. */
    RED;

    /** The style class that colours a chip, {@code tw-status-amber} for example. */
    public String styleClass() {
        return "tw-status-" + name().toLowerCase(Locale.ROOT);
    }
}
