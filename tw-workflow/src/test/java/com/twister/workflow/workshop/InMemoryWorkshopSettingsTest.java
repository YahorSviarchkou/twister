package com.twister.workflow.workshop;

/** The fake the scenarios run on keeps the same contract as the storage adapter. */
class InMemoryWorkshopSettingsTest extends WorkshopSettingsContract {

    @Override
    protected WorkshopSettings settings() {
        return new InMemoryWorkshopSettings();
    }
}
