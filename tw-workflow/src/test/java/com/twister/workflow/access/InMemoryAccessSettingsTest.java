package com.twister.workflow.access;

class InMemoryAccessSettingsTest extends AccessSettingsContract {

    private final AccessSettingsStore settings = new InMemoryAccessSettings();

    @Override
    protected AccessSettingsStore settings() {
        return settings;
    }
}
