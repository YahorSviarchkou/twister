package com.twister.persistence.shared.backup;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Database copies, only for an app that sets {@code twister.backup.directory}; see {@link BackupProperties}. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "twister.backup", name = "directory")
@EnableConfigurationProperties(BackupProperties.class)
public class BackupConfiguration {

    @Bean
    public SqliteBackup sqliteBackup(DataSource dataSource, ObjectProvider<Clock> clock, BackupProperties properties) {
        return new SqliteBackup(dataSource, clock.getIfAvailable(Clock::systemDefaultZone), properties);
    }

    // An app with its own strategy gets no copy before the migrations.
    @Bean
    @ConditionalOnMissingBean
    public FlywayMigrationStrategy backupBeforeMigration(SqliteBackup backup, BackupProperties properties) {
        return new BackupBeforeMigration(backup, properties.onStartup());
    }

    @Bean
    public BackupSchedule backupSchedule(SqliteBackup backup, BackupProperties properties) {
        return new BackupSchedule(backup, properties);
    }
}
