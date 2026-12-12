package com.twister.workflow.access;

import com.twister.domain.access.AccessSettings;

public interface AccessSettingsStore {

    /** Loads the stored settings or the default PIN mode at version zero. */
    AccessSettings load();

    /**
     * Saves the mode and advances the version by one. Version zero inserts the first row.
     *
     * @throws com.twister.workflow.shared.StaleDataException if the stored version no longer matches
     */
    void save(AccessSettings settings);
}
