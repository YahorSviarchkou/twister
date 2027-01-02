package com.twister.workflow.workshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.shared.DomainException;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.shared.StaleDataException;
import java.util.Currency;
import org.junit.jupiter.api.Test;

/**
 * The {@link WorkshopSettings} contract. Every implementation extends this class, so the in-memory fake the scenarios
 * run on and the storage adapter behave the same.
 */
public abstract class WorkshopSettingsContract {

    private static final WorkshopDetails SPICA = new WorkshopDetails(
            "Велосервис «Спица»",
            "ул. Лесная, 14",
            "+7 495 120-44-80",
            "spica@velo.ru",
            "spica.example",
            "770123456789",
            "Хранение — 30 дней.\nГарантия на работы — 30 дней.",
            "Гарантия на работы — 30 дней.\nНа запчасти — от производителя.");
    private static final Currency BYN = Currency.getInstance("BYN");

    /** A new, empty store for each test. */
    protected abstract WorkshopSettings settings();

    @Test
    void nothingStoredIsAWorkshopNotSetUp() {
        assertThat(settings().load()).isEqualTo(Workshop.notSetUp());
    }

    @Test
    void savedWorkshopIsLoadedAsSavedWithTheNextVersion() {
        WorkshopSettings settings = settings();

        settings.save(new Workshop(SPICA, PaperFormat.ROLL_80, BYN, 0));

        assertThat(settings.load()).isEqualTo(new Workshop(SPICA, PaperFormat.ROLL_80, BYN, 1));
    }

    @Test
    void everySaveReplacesTheDetails() {
        WorkshopSettings settings = settings();
        settings.save(new Workshop(SPICA, PaperFormat.ROLL_80, BYN, 0));
        var renamed = new WorkshopDetails("Spica", null, null, null, null, null, null, null);

        settings.save(new Workshop(renamed, PaperFormat.A4, null, 1));

        assertThat(settings.load()).isEqualTo(new Workshop(renamed, PaperFormat.A4, null, 2));
    }

    @Test
    void workshopSavedBySomeoneElseSinceLoadingIsNotOverwritten() {
        WorkshopSettings settings = settings();
        settings.save(new Workshop(SPICA, PaperFormat.A4, null, 0));
        var other = new WorkshopDetails("Other", null, null, null, null, null, null, null);

        // Two owners opened the empty screen; the first one saved already.
        assertThatThrownBy(() -> settings.save(new Workshop(other, PaperFormat.A4, null, 0)))
                .isInstanceOf(StaleDataException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("workshop.stale"));
        settings.save(new Workshop(other, PaperFormat.A4, null, 1));
        assertThatThrownBy(() -> settings.save(new Workshop(SPICA, PaperFormat.A4, null, 1)))
                .isInstanceOf(StaleDataException.class);
        // A version from the future is as stale as one from the past.
        assertThatThrownBy(() -> settings.save(new Workshop(SPICA, PaperFormat.A4, null, 5)))
                .isInstanceOf(StaleDataException.class);

        assertThat(settings.load()).isEqualTo(new Workshop(other, PaperFormat.A4, null, 2));
    }
}
