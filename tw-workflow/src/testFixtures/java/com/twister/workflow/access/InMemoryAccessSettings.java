package com.twister.workflow.access;

import com.twister.domain.access.AccessSettings;
import com.twister.workflow.shared.StaleDataException;

public class InMemoryAccessSettings implements AccessSettingsStore {

    private AccessSettings stored = AccessSettings.defaults();

    @Override
    public synchronized AccessSettings load() {
        return stored;
    }

    @Override
    public synchronized void save(AccessSettings settings) {
        if (settings.version() != stored.version()) {
            throw new StaleDataException("access.settings", 1);
        }
        stored = new AccessSettings(settings.mode(), stored.version() + 1);
    }
}
