package com.twister.persistence.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BackupRetentionTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 25);

    private final BackupRetention retention = new BackupRetention(14, 9);

    @Test
    void keepsTheNewestCopyOfFourteenDaysAndOneAWeekForTwoMonths() {
        var copies = new ArrayList<BackupName>();
        for (int day = 0; day < 100; day++) {
            copies.add(copy(FRIDAY.minusDays(day), "090000", "startup"));
            copies.add(copy(FRIDAY.minusDays(day), "190000", "exit"));
        }

        copies.removeAll(retention.expired(copies));

        assertThat(copies).allMatch(copy -> copy.reason().equals("exit"));
        var days = copies.stream().map(copy -> copy.at().toLocalDate()).toList();
        // Fourteen days back to Saturday the 12th, then the Sundays that end the six weeks before.
        assertThat(days.subList(0, 14)).startsWith(FRIDAY).endsWith(LocalDate.of(2026, 12, 12));
        assertThat(days.subList(14, days.size()))
                .containsExactly(
                        LocalDate.of(2026, 12, 6),
                        LocalDate.of(2026, 11, 29),
                        LocalDate.of(2026, 11, 22),
                        LocalDate.of(2026, 11, 15),
                        LocalDate.of(2026, 11, 8),
                        LocalDate.of(2026, 11, 1));
    }

    @Test
    void aWorkshopThatWasClosedKeepsItsHistory() {
        var copies = List.of(
                copy(FRIDAY, "090000", "startup"),
                copy(FRIDAY.minusDays(90), "190000", "exit"),
                copy(FRIDAY.minusDays(91), "190000", "exit"));

        assertThat(retention.expired(copies)).isEmpty();
    }

    @Test
    void copiesFromBeforeAMigrationHaveTheirOwnPlaces() {
        var copies = List.of(
                copy(FRIDAY.minusDays(300), "090000", "schema-9"),
                copy(FRIDAY.minusDays(200), "090000", "schema-10"),
                copy(FRIDAY.minusDays(100), "090000", "schema-11"),
                copy(FRIDAY, "090000", "schema-12"),
                copy(FRIDAY, "090500", "schema-12"));

        assertThat(retention.expired(copies))
                .containsExactlyInAnyOrder(
                        copy(FRIDAY.minusDays(300), "090000", "schema-9"), copy(FRIDAY, "090000", "schema-12"));
    }

    @Test
    void onlyNamesTheAppGivesAreCopies() {
        assertThat(BackupName.parse("twister-20261225-190000-000-exit.db")).contains(copy(FRIDAY, "190000", "exit"));
        for (String other : List.of(
                "twister.db",
                "twister-old.db",
                "twister-20261225-190000-000-exit.db.part",
                "twister-20261225-190000-000-exit (1).db",
                "twister-20269925-190000-000-exit.db")) {
            assertThat(BackupName.parse(other)).as(other).isEmpty();
        }
    }

    private static BackupName copy(LocalDate day, String time, String reason) {
        return BackupName.parse(
                        "twister-%s-%s-000-%s.db".formatted(day.toString().replace("-", ""), time, reason))
                .orElseThrow();
    }
}
