package com.twister.persistence.shared.backup;

import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.StartupRestore;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AbstractDependsOnBeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Database copies, only for an app that sets {@code twister.backup.directory}; see {@link BackupProperties}. The copy
 * before the migrations is part of the migration strategy of {@code PersistenceConfiguration}.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "twister.backup", name = "directory")
@EnableConfigurationProperties(BackupProperties.class)
public class BackupConfiguration {

    @Bean
    BackupState backupState(BackupProperties properties) {
        return new BackupState(properties.stateFile());
    }

    @Bean
    SqliteBackup sqliteBackup(
            DataSource dataSource, ObjectProvider<Clock> clock, BackupProperties properties, BackupState state) {
        return new SqliteBackup(dataSource, clock.getIfAvailable(Clock::systemDefaultZone), properties, state);
    }

    @Bean
    SecondBackupFolder backups(
            SqliteBackup backup, BackupState state, ObjectProvider<Clock> clock, BackupProperties properties) {
        return new SecondBackupFolder(backup, state, clock.getIfAvailable(Clock::systemDefaultZone), properties);
    }

    @Bean(initMethod = "beforeOpening")
    DatabaseRestore databaseRestore(
            BackupProperties properties,
            BackupState state,
            ObjectProvider<Clock> clock,
            ObjectProvider<StartupRestore> app) {
        return new DatabaseRestore(
                properties,
                state,
                clock.getIfAvailable(Clock::systemDefaultZone),
                app.getIfAvailable(RefusingRestore::new));
    }

    /** Nothing may open the database, or create a missing one, before {@link DatabaseRestore} has looked at it. */
    @Bean
    static BeanFactoryPostProcessor restoreBeforeTheDataSource() {
        return new AbstractDependsOnBeanFactoryPostProcessor(DataSource.class, DatabaseRestore.class) {};
    }

    @Bean
    BackupSchedule backupSchedule(SqliteBackup backup, SecondBackupFolder second, BackupProperties properties) {
        return new BackupSchedule(backup, second, properties);
    }

    /** For an app that cannot ask: it does not start, rather than with an empty database. */
    private static final class RefusingRestore implements StartupRestore {

        @Override
        public Optional<Path> choose(Problem problem, List<DatabaseCopy> copies, String refusedKey) {
            throw new IllegalStateException("The database is " + problem + ", copies: " + copies);
        }

        @Override
        public RuntimeException failed(Exception cause) {
            return new IllegalStateException("The prepared copy could not replace the database", cause);
        }
    }
}
