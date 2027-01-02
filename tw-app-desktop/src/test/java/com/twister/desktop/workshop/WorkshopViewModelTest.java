package com.twister.desktop.workshop;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.workshop.ChangeWorkshop;
import com.twister.workflow.workshop.WorkshopTestWorkflow;
import java.util.Currency;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkshopViewModelTest {

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final WorkshopTestWorkflow workflow = new WorkshopTestWorkflow(session);
    private final WorkshopViewModel model = new WorkshopViewModel(
            workflow.show, workflow.change, new RolePermissions(), session, new DirectBackground());

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    }

    @Test
    void ownerFillsInANewWorkshop() {
        model.load();

        assertThat(model.loadedProperty().get()).isTrue();
        assertThat(model.nameProperty().get()).isEmpty();
        assertThat(model.paperFormatProperty().get()).isEqualTo(PaperFormat.A4);

        model.nameProperty().set("Велосервис «Спица»");
        model.addressProperty().set("ул. Лесная, 14");
        model.intakeTermsProperty().set("Хранение — 30 дней.\nГарантия — 30 дней.");
        model.warrantyProperty().set("30 дней на работы.");
        model.currencyProperty().set(Currency.getInstance("BYN"));
        model.paperFormatProperty().set(PaperFormat.ROLL_80);
        model.save();

        assertThat(model.doneKeyProperty().get()).isEqualTo("workshopScreen.saved");
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(workflow.settings.load())
                .isEqualTo(new Workshop(
                        new WorkshopDetails(
                                "Велосервис «Спица»",
                                "ул. Лесная, 14",
                                null,
                                null,
                                null,
                                null,
                                "Хранение — 30 дней.\nГарантия — 30 дней.",
                                "30 дней на работы."),
                        PaperFormat.ROLL_80,
                        Currency.getInstance("BYN"),
                        1));
    }

    @Test
    void showsTheStoredWorkshopAndSavesAgainOverIt() {
        workflow.change.handle(new ChangeWorkshop(
                "Spica",
                null,
                "+7 495 120-44-80",
                null,
                "spica.example",
                "7701",
                null,
                null,
                PaperFormat.ROLL_80,
                null,
                0));

        model.load();

        assertThat(model.nameProperty().get()).isEqualTo("Spica");
        assertThat(model.phoneProperty().get()).isEqualTo("+7 495 120-44-80");
        assertThat(model.websiteProperty().get()).isEqualTo("spica.example");
        assertThat(model.taxIdProperty().get()).isEqualTo("7701");
        assertThat(model.emailProperty().get()).isEmpty();
        assertThat(model.addressProperty().get()).isEmpty();
        assertThat(model.intakeTermsProperty().get()).isEmpty();
        assertThat(model.paperFormatProperty().get()).isEqualTo(PaperFormat.ROLL_80);

        model.emailProperty().set(" spica@velo.example ");
        model.save();
        // The form shows what was stored, and saves next time over the new version.
        assertThat(model.emailProperty().get()).isEqualTo("spica@velo.example");
        model.paperFormatProperty().set(PaperFormat.A4);
        model.save();

        assertThat(model.errorKeyProperty().get()).isNull();
        Workshop stored = workflow.settings.load();
        assertThat(stored.version()).isEqualTo(3);
        assertThat(stored.paperFormat()).isEqualTo(PaperFormat.A4);
        assertThat(stored.details().email()).isEqualTo("spica@velo.example");
    }

    @Test
    void problemNamesTheFieldAndKeepsTheForm() {
        model.load();
        model.nameProperty().set(" ");
        model.taxIdProperty().set("7701");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("workshop.name.missing");
        assertThat(model.errorField().get()).isEqualTo("name");
        assertThat(model.taxIdProperty().get()).isEqualTo("7701");
        assertThat(model.doneKeyProperty().get()).isNull();

        model.nameProperty().set("Spica");
        model.intakeTermsProperty().set("x".repeat(WorkshopDetails.INTAKE_TERMS_MAX + 1));
        model.save();

        assertThat(model.errorField().get()).isEqualTo("intakeTerms");
        assertThat(workflow.settings.load()).isEqualTo(Workshop.notSetUp());

        model.intakeTermsProperty().set("");
        model.save();

        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.errorField().get()).isNull();
    }

    @Test
    void saveOverAnotherOwnersChangeIsRefused() {
        model.load();
        // Another owner saves first, at another desk.
        workflow.change.handle(
                new ChangeWorkshop("Other", null, null, null, null, null, null, null, PaperFormat.A4, null, 0));
        model.nameProperty().set("Spica");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("workshop.stale");
        assertThat(model.errorField().get()).isNull();
        assertThat(workflow.settings.load().details().name()).isEqualTo("Other");
    }

    @Test
    void someoneWhoIsNotTheOwnerCannotSave() {
        model.load();
        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        model.nameProperty().set("Spica");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(workflow.settings.load()).isEqualTo(Workshop.notSetUp());
    }

    // The settings screen also opens for whoever manages the staff only, for its sign-in section.
    @Test
    void theWorkshopSectionsShowOnlyForWhoeverMayChangeTheWorkshop() {
        model.load();
        assertThat(model.mayManageProperty().get()).as("owner").isTrue();

        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        model.load();
        assertThat(model.mayManageProperty().get()).as("front desk").isFalse();
    }

    @Test
    void aSecondSaveWaitsForTheFirst() {
        var held = new HeldBackground();
        var slow = new WorkshopViewModel(workflow.show, workflow.change, new RolePermissions(), session, held);
        slow.load();
        held.finishAll();
        slow.nameProperty().set("Velo");

        slow.save();
        slow.save();
        assertThat(held.waiting()).isOne();
        assertThat(slow.savingProperty().get()).isTrue();
        held.finishAll();

        assertThat(slow.savingProperty().get()).isFalse();
        assertThat(slow.errorKeyProperty().get()).as("not refused as outdated").isNull();
    }

    @Test
    void theCurrenciesAreThoseInUseWithTwoDecimals() {
        assertThat(WorkshopViewModel.currencies())
                .extracting(Currency::getCurrencyCode)
                .contains("AMD", "BYN", "EUR", "GBP", "GEL", "KZT", "RUB", "USD", "UZS")
                .doesNotContain("JPY", "KWD", "BYR", "RUR")
                .doesNotHaveDuplicates()
                .isSorted();
    }

    @Test
    void whatIsTypedWhileItIsStoredStaysForTheNextSave() {
        var held = new HeldBackground();
        var slow = new WorkshopViewModel(workflow.show, workflow.change, new RolePermissions(), session, held);
        slow.load();
        held.finishAll();
        slow.nameProperty().set("Velo");
        slow.warrantyProperty().set("30 days");
        slow.save();

        slow.warrantyProperty().set("90 days");
        held.finishAll();

        assertThat(slow.warrantyProperty().get()).isEqualTo("90 days");
        slow.save();
        held.finishAll();
        assertThat(slow.errorKeyProperty().get()).isNull();
        assertThat(workflow.settings.load().details().warranty()).isEqualTo("90 days");
    }
}
