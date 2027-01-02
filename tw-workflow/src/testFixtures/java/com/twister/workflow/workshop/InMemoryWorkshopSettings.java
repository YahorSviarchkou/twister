package com.twister.workflow.workshop;

import com.twister.domain.workshop.Workshop;
import com.twister.workflow.shared.StaleDataException;
import java.util.Objects;

/** Keeps the workshop in a field, with the version check of the database. */
public class InMemoryWorkshopSettings implements WorkshopSettings {

    private Workshop stored = Workshop.notSetUp();

    @Override
    public Workshop load() {
        return stored;
    }

    @Override
    public void save(Workshop workshop) {
        Objects.requireNonNull(workshop.details(), "details");
        if (workshop.version() != stored.version()) {
            throw new StaleDataException("workshop", workshop.version());
        }
        stored = new Workshop(workshop.details(), workshop.paperFormat(), workshop.currency(), stored.version() + 1);
    }
}
