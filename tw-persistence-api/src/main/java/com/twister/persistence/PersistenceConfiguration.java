package com.twister.persistence;

import com.twister.persistence.access.JpaUserAccounts;
import com.twister.persistence.customer.JpaCustomerDao;
import com.twister.persistence.entity.AuditableEntity;
import com.twister.persistence.mapper.reference.CountryRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.ServiceTypeRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareBrandRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.SpareTypeRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.TransportBrandRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.TransportRepositoryMapper;
import com.twister.persistence.mapper.reference.TransportRepositoryMapperImpl;
import com.twister.persistence.mapper.reference.TransportTypeRepositoryMapperImpl;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.access.UserAccountJpaRepository;
import com.twister.persistence.repository.reference.TransportRepository;
import com.twister.persistence.shared.StrictSqliteDialect;
import com.twister.persistence.vehicle.JpaVehicleDao;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.Optional;
import org.hibernate.cfg.JdbcSettings;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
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
@EnableJpaRepositories(basePackageClasses = CustomerRepository.class)
@EntityScan(basePackageClasses = AuditableEntity.class)
@EnableJpaAuditing
@Import({
    CountryRepositoryMapperImpl.class,
    ServiceTypeRepositoryMapperImpl.class,
    SpareBrandRepositoryMapperImpl.class,
    SpareRepositoryMapperImpl.class,
    SpareTypeRepositoryMapperImpl.class,
    TransportBrandRepositoryMapperImpl.class,
    TransportRepositoryMapperImpl.class,
    TransportTypeRepositoryMapperImpl.class
})
public class PersistenceConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public UserAccounts userAccounts(UserAccountJpaRepository repository) {
        return new JpaUserAccounts(repository);
    }

    @Bean
    @ConditionalOnMissingBean
    public CustomerDao customerDao(CustomerRepository repository) {
        return new JpaCustomerDao(repository);
    }

    @Bean
    @ConditionalOnMissingBean
    public VehicleDao vehicleDao(TransportRepository repository, TransportRepositoryMapper mapper) {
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
    public AuditorAware<String> auditorAware() {
        return () -> Optional.of("SYSTEM");
    }
}
