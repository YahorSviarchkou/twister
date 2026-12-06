package com.twister.workflow.workshop;

import com.twister.domain.workshop.Workshop;

/** Keeps the one {@link Workshop} of the installation: its details and print settings. */
public interface WorkshopSettings {

    /** The stored workshop, or {@link Workshop#notSetUp()} while nothing is stored. */
    Workshop load();

    /**
     * Replaces the stored workshop and raises its version by one.
     *
     * @param workshop with its details, at the version it was loaded at ({@code 0} for the first save)
     * @throws com.twister.workflow.shared.StaleDataException {@code workshop.stale} if someone saved it since
     */
    void save(Workshop workshop);
}
