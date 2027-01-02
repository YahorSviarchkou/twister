package com.twister.workflow.workshop;

import com.twister.domain.access.Permission;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeWorkshopHandler {

    private final WorkshopSettings settings;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ChangeWorkshopHandler(WorkshopSettings settings, CurrentActor actor, AccessPolicy access) {
        this.settings = settings;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return the workshop as stored, with its new version
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the workshop
     * @throws com.twister.domain.shared.DomainException if a detail is missing or too long, the paper format is
     *     missing, or the currency does not have two decimals
     * @throws com.twister.workflow.shared.StaleDataException if someone saved the workshop since the owner opened it
     */
    public Workshop handle(ChangeWorkshop command) {
        access.require(actor.current(), Permission.WORKSHOP_MANAGE);
        var details = new WorkshopDetails(
                command.name(),
                command.address(),
                command.phone(),
                command.email(),
                command.website(),
                command.taxId(),
                command.intakeTerms(),
                command.warranty());
        settings.save(new Workshop(details, command.paperFormat(), command.currency(), command.version()));
        return settings.load();
    }
}
