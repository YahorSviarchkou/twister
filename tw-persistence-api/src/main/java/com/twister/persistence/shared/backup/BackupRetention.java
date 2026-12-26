package com.twister.persistence.shared.backup;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which copies stay (tw-docs/adr/0009): the newest of each of the last days, then one a week, then the newest of each
 * of the last three schema versions from before a migration. Days and weeks without a copy do not count, so a workshop
 * that was closed for a month still has its history.
 */
record BackupRetention(int days, int weeks) {

    private static final int SCHEMAS = 3;

    /** The copies that may go. */
    List<BackupName> expired(Collection<BackupName> copies) {
        Set<LocalDate> keptDays = new HashSet<>();
        Set<String> keptWeeks = new HashSet<>();
        Set<String> keptSchemas = new HashSet<>();
        return copies.stream()
                .sorted(Comparator.reverseOrder())
                .filter(copy -> {
                    if (!copy.ordinary()) {
                        // Several copies of one schema come from an update that failed and was tried again.
                        return !takes(keptSchemas, copy.schema(), SCHEMAS);
                    }
                    LocalDate day = copy.at().toLocalDate();
                    // Both are asked: the newest copy of a day may also be the one of its week.
                    boolean ofDay = takes(keptDays, day, days);
                    boolean ofWeek = takes(keptWeeks, weekOf(day), weeks);
                    return !ofDay && !ofWeek;
                })
                .toList();
    }

    private static <T> boolean takes(Set<T> kept, T slot, int slots) {
        return kept.size() < slots && kept.add(slot);
    }

    private static String weekOf(LocalDate day) {
        return day.get(IsoFields.WEEK_BASED_YEAR) + "-" + day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }
}
