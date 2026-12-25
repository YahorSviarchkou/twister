package com.twister.persistence.shared.backup;

import com.twister.workflow.shared.DatabaseNotCopiedException;
import com.twister.workflow.shared.DatabaseNotCopiedRefusal;
import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;

/**
 * Copies the database at the start. With migrations pending on a database that holds data, the copy is the only way
 * back to the previous version of the app, so without one nothing is migrated and the start is refused. When there is
 * nothing to migrate, a failed copy does not stop the start (tw-docs/adr/0009).
 */
public class BackupBeforeMigration implements FlywayMigrationStrategy {

    private final SqliteBackup backup;
    private final BackupProperties properties;
    private final DatabaseNotCopiedRefusal refusal;

    /** @param refusal what is thrown when the copy before a migration failed */
    public BackupBeforeMigration(SqliteBackup backup, BackupProperties properties, DatabaseNotCopiedRefusal refusal) {
        this.backup = backup;
        this.properties = properties;
        this.refusal = refusal;
    }

    @Override
    public void migrate(Flyway flyway) {
        if (flyway.info().pending().length > 0) {
            copyOrRefuse(flyway);
        } else if (properties.onStartup()) {
            backup.create("startup");
        }
        flyway.migrate();
    }

    private void copyOrRefuse(Flyway flyway) {
        var current = flyway.info().current();
        String version = current == null || current.getVersion() == null
                ? "0"
                : current.getVersion().getVersion();
        if (backup.createBeforeMigration(version) instanceof BackupResult.Failed(Exception cause)) {
            throw refusal.refuse(new DatabaseNotCopiedException(properties.directory(), cause));
        }
    }
}
