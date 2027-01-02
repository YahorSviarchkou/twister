package com.twister.persistence;

import com.twister.domain.reference.Country;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleType;
import com.twister.persistence.access.JdbcAccessEvents;
import com.twister.persistence.access.JdbcAccessSettings;
import com.twister.persistence.access.JpaUserAccounts;
import com.twister.persistence.customer.JdbcCustomerVisits;
import com.twister.persistence.customer.JpaCustomerDao;
import com.twister.persistence.entity.AuditableEntity;
import com.twister.persistence.mapper.reference.CountryRepositoryMapper;
import com.twister.persistence.mapper.reference.CountryRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.ServiceTypeRepositoryMapper;
import com.twister.persistence.mapper.reference.ServiceTypeRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareBrandRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareBrandRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareTypeRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareTypeRepositoryMapperImpl;
import com.twister.persistence.order.JdbcOrderQueries;
import com.twister.persistence.order.JdbcOrderRepository;
import com.twister.persistence.reference.JpaReferenceDao;
import com.twister.persistence.reference.JpaSpareDao;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.access.UserAccountJpaRepository;
import com.twister.persistence.repository.reference.CountryRepository;
import com.twister.persistence.repository.reference.ServiceTypeRepository;
import com.twister.persistence.repository.reference.SpareBrandRepository;
import com.twister.persistence.repository.reference.SpareRepository;
import com.twister.persistence.repository.reference.SpareTypeRepository;
import com.twister.persistence.shared.SearchFunctionDataSource;
import com.twister.persistence.shared.SignedInAuditor;
import com.twister.persistence.shared.StrictSqliteDialect;
import com.twister.persistence.shared.backup.BackupBeforeMigration;
import com.twister.persistence.shared.backup.BackupConfiguration;
import com.twister.persistence.shared.backup.BackupProperties;
import com.twister.persistence.shared.backup.SqliteBackup;
import com.twister.persistence.shared.migration.NewerDatabaseCheck;
import com.twister.persistence.shared.transaction.SerialTransactionsConfiguration;
import com.twister.persistence.stock.JdbcStockMovements;
import com.twister.persistence.vehicle.JpaVehicleDao;
import com.twister.persistence.vehicle.VehicleBrandRepository;
import com.twister.persistence.vehicle.VehicleBrandRepositoryMapper;
import com.twister.persistence.vehicle.VehicleBrandRepositoryMapperImpl;
import com.twister.persistence.vehicle.VehicleEntity;
import com.twister.persistence.vehicle.VehicleRepository;
import com.twister.persistence.vehicle.VehicleRepositoryMapper;
import com.twister.persistence.vehicle.VehicleRepositoryMapperImpl;
import com.twister.persistence.vehicle.VehicleTypeRepository;
import com.twister.persistence.vehicle.VehicleTypeRepositoryMapper;
import com.twister.persistence.vehicle.VehicleTypeRepositoryMapperImpl;
import com.twister.persistence.workshop.JdbcWorkshopSettings;
import com.twister.workflow.access.AccessEvents;
import com.twister.workflow.access.AccessSettingsStore;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.backup.BackupStatus;
import com.twister.workflow.backup.Backups;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.DatabaseRestores;
import com.twister.workflow.customer.CustomerVisits;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DatabaseNotCopiedRefusal;
import com.twister.workflow.shared.NewerDatabaseRefusal;
import com.twister.workflow.stock.StockMovements;
import com.twister.workflow.vehicle.VehicleDao;
import com.twister.workflow.workshop.WorkshopSettings;
import java.nio.file.Path;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.hibernate.cfg.JdbcSettings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// Must precede Boot's repository scan, which would register the same repositories again for an app above this package.
// TODO(discuss): apps now need their own @EntityScan and @EnableJpaRepositories; decide if plugins may add JPA types
@AutoConfiguration(before = DataJpaRepositoriesAutoConfiguration.class)
@EnableJpaRepositories(basePackageClasses = {CustomerRepository.class, VehicleRepository.class})
@EntityScan(basePackageClasses = {AuditableEntity.class, VehicleEntity.class})
@EnableJpaAuditing
@Import({
    BackupConfiguration.class,
    SerialTransactionsConfiguration.class,
    CountryRepositoryMapperImpl.class,
    ServiceTypeRepositoryMapperImpl.class,
    SpareBrandRepositoryMapperImpl.class,
    SpareRepositoryMapperImpl.class,
    SpareTypeRepositoryMapperImpl.class,
    VehicleBrandRepositoryMapperImpl.class,
    VehicleRepositoryMapperImpl.class,
    VehicleTypeRepositoryMapperImpl.class
})
public class PersistenceConfiguration {

    /**
     * Wraps the data source in a {@link SearchFunctionDataSource}, so that Hibernate, JDBC and Flyway get connections
     * with the search function. Static, so that it does not create this configuration early.
     */
    @Bean
    public static BeanPostProcessor searchFunctions() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof DataSource dataSource && !(bean instanceof SearchFunctionDataSource)
                        ? new SearchFunctionDataSource(dataSource)
                        : bean;
            }
        };
    }

    /**
     * Refuses a database from a newer build, then copies the database when {@link BackupConfiguration} is active, then
     * migrates. {@link NewerDatabaseRefusal} and {@link DatabaseNotCopiedRefusal} beans of the app say how a newer
     * database and a failed copy before a migration stop the start. An app with its own strategy gets neither the check
     * nor the copy.
     */
    @Bean
    @ConditionalOnMissingBean
    public FlywayMigrationStrategy flywayMigrationStrategy(
            ObjectProvider<SqliteBackup> backup,
            ObjectProvider<BackupProperties> backupProperties,
            ObjectProvider<NewerDatabaseRefusal> refusal,
            ObjectProvider<DatabaseNotCopiedRefusal> notCopied) {
        SqliteBackup copies = backup.getIfAvailable();
        FlywayMigrationStrategy migration = copies == null
                ? Flyway::migrate
                : new BackupBeforeMigration(
                        copies, backupProperties.getObject(), notCopied.getIfAvailable(() -> failure -> failure));
        return new NewerDatabaseCheck(migration, refusal.getIfAvailable(() -> newer -> newer));
    }

    /** For an app without {@link BackupConfiguration}: it makes no copies and says so. */
    @Bean
    @ConditionalOnMissingBean
    public Backups noBackups() {
        return new Backups() {
            @Override
            public BackupStatus status() {
                return new BackupStatus(null, null);
            }

            @Override
            public void copyNow() {}

            @Override
            public void useSecondFolder(Path folder) {
                throw new DomainException("backup.folder.unusable");
            }
        };
    }

    /** The counterpart of {@link #noBackups()}. */
    @Bean
    @ConditionalOnMissingBean
    public DatabaseRestores noRestores() {
        return new DatabaseRestores() {
            @Override
            public List<DatabaseCopy> copies() {
                return List.of();
            }

            @Override
            public void prepare(Path file) {
                throw new DomainException("backup.restore.missing");
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    public UserAccounts userAccounts(UserAccountJpaRepository repository) {
        return new JpaUserAccounts(repository);
    }

    @Bean
    @ConditionalOnMissingBean
    public AccessEvents accessEvents(DataSource dataSource) {
        return new JdbcAccessEvents(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public AccessSettingsStore accessSettings(DataSource dataSource) {
        return new JdbcAccessSettings(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public OrderRepository orderRepository(DataSource dataSource) {
        return new JdbcOrderRepository(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public OrderQueries orderQueries(DataSource dataSource) {
        return new JdbcOrderQueries(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public StockMovements stockMovements(DataSource dataSource) {
        return new JdbcStockMovements(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public CustomerDao customerDao(CustomerRepository repository, DataSource dataSource) {
        return new JpaCustomerDao(repository, dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public CustomerVisits customerVisits(DataSource dataSource) {
        return new JdbcCustomerVisits(dataSource);
    }

    @Bean
    @ConditionalOnMissingBean
    public WorkshopSettings workshopSettings(DataSource dataSource, AuditorAware<String> auditor) {
        return new JdbcWorkshopSettings(dataSource, auditor);
    }

    // One reference DAO per kind, declared with its domain type: use cases and reference services inject
    // ReferenceDao<T>, and Spring tells the beans apart by the generic return type.
    @Bean
    public ReferenceDao<Country> countryDao(CountryRepository repository, CountryRepositoryMapper mapper) {
        return new JpaReferenceDao<>("country", repository, mapper);
    }

    @Bean
    public ReferenceDao<ServiceType> serviceTypeDao(
            ServiceTypeRepository repository, ServiceTypeRepositoryMapper mapper) {
        return new JpaReferenceDao<>("serviceType", repository, mapper);
    }

    @Bean
    public ReferenceDao<SpareBrand> spareBrandDao(SpareBrandRepository repository, SpareBrandRepositoryMapper mapper) {
        return new JpaReferenceDao<>("spareBrand", repository, mapper);
    }

    @Bean
    public ReferenceDao<SpareType> spareTypeDao(SpareTypeRepository repository, SpareTypeRepositoryMapper mapper) {
        return new JpaReferenceDao<>("spareType", repository, mapper);
    }

    @Bean
    public ReferenceDao<VehicleType> vehicleTypeDao(
            VehicleTypeRepository repository, VehicleTypeRepositoryMapper mapper) {
        return new JpaReferenceDao<>("vehicleType", repository, mapper);
    }

    @Bean
    public ReferenceDao<VehicleBrand> vehicleBrandDao(
            VehicleBrandRepository repository, VehicleBrandRepositoryMapper mapper) {
        return new JpaReferenceDao<>("vehicleBrand", repository, mapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public SpareDao spareDao(SpareRepository repository, SpareRepositoryMapper mapper) {
        return new JpaSpareDao(repository, mapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public VehicleDao vehicleDao(VehicleRepository repository, VehicleRepositoryMapper mapper) {
        return new JpaVehicleDao(repository, mapper);
    }

    /**
     * Uses {@link StrictSqliteDialect} on SQLite, so that Hibernate can validate the schema against the {@code STRICT}
     * tables. A dialect set by the app wins.
     */
    @Bean
    public HibernatePropertiesCustomizer strictSqliteDialect(Environment environment) {
        return properties -> {
            if (environment.getProperty("spring.datasource.url", "").startsWith("jdbc:sqlite:")) {
                properties.putIfAbsent(JdbcSettings.DIALECT, StrictSqliteDialect.class.getName());
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditorAware<String> auditorAware(ObjectProvider<CurrentActor> actor) {
        return new SignedInAuditor(actor::getIfAvailable);
    }
}
