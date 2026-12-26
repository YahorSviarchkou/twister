package com.twister.persistence.shared.backup;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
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

    @Bean
    BackupSchedule backupSchedule(SqliteBackup backup, SecondBackupFolder second, BackupProperties properties) {
        return new BackupSchedule(backup, second, properties);
    }
}
