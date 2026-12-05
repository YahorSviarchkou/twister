package com.twister.persistence.shared.backup;

import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;

/** Copies the database before Flyway migrates it, so a failed or unwanted migration can be undone by hand. */
public class BackupBeforeMigration implements FlywayMigrationStrategy {

    private final SqliteBackup backup;
    private final boolean enabled;

    public BackupBeforeMigration(SqliteBackup backup, boolean enabled) {
        this.backup = backup;
        this.enabled = enabled;
    }

    @Override
    public void migrate(Flyway flyway) {
        if (enabled) {
            backup.create("startup");
        }
        flyway.migrate();
    }
}
