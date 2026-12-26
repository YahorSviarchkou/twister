package com.twister.persistence.shared.migration;

import com.twister.workflow.shared.NewerDatabaseException;
import com.twister.workflow.shared.NewerDatabaseRefusal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationVersion;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;

/**
 * Refuses a database that a newer build has migrated, before the given strategy copies or migrates it
 * (tw-docs/adr/0009). An empty database and an older one go on to the strategy.
 *
 * <p>Flyway alone would not stop: its default {@code ignoreMigrationPatterns} of {@code *:future} lets validation
 * pass, and {@code migrate} only logs a warning, so this build would run on a schema it does not know.
 */
public class NewerDatabaseCheck implements FlywayMigrationStrategy {

    // Applied migrations above the newest one this build has.
    private static final Set<MigrationState> NEWER =
            EnumSet.of(MigrationState.FUTURE_SUCCESS, MigrationState.FUTURE_FAILED);

    private final FlywayMigrationStrategy migration;
    private final NewerDatabaseRefusal refusal;

    /**
     * @param migration what runs on a database this build can open: the copy and the migrations
     * @param refusal what is thrown for a newer database
     */
    public NewerDatabaseCheck(FlywayMigrationStrategy migration, NewerDatabaseRefusal refusal) {
        this.migration = migration;
        this.refusal = refusal;
    }

    /** Throws what {@link NewerDatabaseRefusal} returns, before anything is written, if the database is newer. */
    @Override
    public void migrate(Flyway flyway) {
        newerThanThisBuild(flyway).ifPresent(newer -> {
            throw refusal.refuse(newer);
        });
        migration.migrate(flyway);
    }

    /** What to refuse the database of {@code flyway} with, empty if this build can open it. Writes nothing. */
    public static Optional<NewerDatabaseException> newerThanThisBuild(Flyway flyway) {
        // Info only reads the schema history.
        MigrationInfo[] all = flyway.info().all();
        var database = newest(Arrays.stream(all).filter(info -> NEWER.contains(info.getState())));
        if (database == null) {
            return Optional.empty();
        }
        var known = newest(Arrays.stream(all).filter(info -> info.getState().isResolved()));
        return Optional.of(new NewerDatabaseException(database.getVersion(), known == null ? "0" : known.getVersion()));
    }

    private static MigrationVersion newest(Stream<MigrationInfo> migrations) {
        return migrations
                .map(MigrationInfo::getVersion)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }
}
