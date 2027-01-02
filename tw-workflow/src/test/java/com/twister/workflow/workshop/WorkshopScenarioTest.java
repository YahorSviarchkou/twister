package com.twister.workflow.workshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.shared.StaleDataException;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The owner fills in the workshop once; everybody at the desk reads it, for example to print a document. */
class WorkshopScenarioTest {

    private static final Actor OWNER = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    private static final Actor MECHANIC = new Actor(UserId.newId(), "Pavel", Set.of(Role.MECHANIC));

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final WorkshopTestWorkflow workflow = new WorkshopTestWorkflow(session);

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = OWNER;
    }

    @Test
    void ownerSetsTheWorkshopUpAndEverybodyReadsIt() {
        assertThat(workflow.show.handle(new ShowWorkshop())).isEqualTo(Workshop.notSetUp());

        Workshop saved = workflow.change.handle(new ChangeWorkshop(
                " Велосервис «Спица» ",
                "ул. Лесная, 14",
                "+7 495 120-44-80",
                "",
                "  ",
                "770123456789",
                "Хранение — 30 дней.\n",
                null,
                PaperFormat.ROLL_80,
                null,
                0));

        var expected = new Workshop(
                new WorkshopDetails(
                        "Велосервис «Спица»",
                        "ул. Лесная, 14",
                        "+7 495 120-44-80",
                        null,
                        null,
                        "770123456789",
                        "Хранение — 30 дней.",
                        null),
                PaperFormat.ROLL_80,
                null,
                1);
        assertThat(saved).isEqualTo(expected);
        session.actor = MECHANIC;
        assertThat(workflow.show.handle(new ShowWorkshop())).isEqualTo(expected);
    }

    @Test
    void laterChangeStartsFromTheVersionShown() {
        Workshop first = workflow.change.handle(change("Spica", PaperFormat.A4, 0));

        Workshop second = workflow.change.handle(change("Spica Bikes", PaperFormat.ROLL_80, first.version()));

        assertThat(second.version()).isEqualTo(2);
        assertThat(second.details().name()).isEqualTo("Spica Bikes");
        assertThat(second.paperFormat()).isEqualTo(PaperFormat.ROLL_80);
        // Someone who opened the screen before the second save repeats the action from fresh data.
        assertThatThrownBy(() -> workflow.change.handle(change("Old", PaperFormat.A4, first.version())))
                .isInstanceOf(StaleDataException.class);
        assertThat(workflow.show.handle(new ShowWorkshop())).isEqualTo(second);
    }

    @Test
    void invalidDetailsStoreNothing() {
        assertThatThrownBy(() -> workflow.change.handle(change("  ", PaperFormat.A4, 0)))
                .isInstanceOf(DomainException.class)
                .extracting("messageKey")
                .isEqualTo("workshop.name.missing");
        assertThatThrownBy(() -> workflow.change.handle(change("Spica", null, 0)))
                .extracting("messageKey")
                .isEqualTo("workshop.paperFormat.missing");
        assertThatThrownBy(() -> workflow.change.handle(new ChangeWorkshop(
                        "Spica", null, "1".repeat(41), null, null, null, null, null, PaperFormat.A4, null, 0)))
                .extracting("messageKey")
                .isEqualTo("workshop.phone.tooLong");

        assertThat(workflow.settings.load()).isEqualTo(Workshop.notSetUp());
    }

    @Test
    void nobodySignedInReadsNothing() {
        session.actor = null;

        assertThatThrownBy(() -> workflow.show.handle(new ShowWorkshop())).isInstanceOf(NotSignedInException.class);
    }

    private static ChangeWorkshop change(String name, PaperFormat paperFormat, long version) {
        return new ChangeWorkshop(name, null, null, null, null, null, null, null, paperFormat, null, version);
    }
}
