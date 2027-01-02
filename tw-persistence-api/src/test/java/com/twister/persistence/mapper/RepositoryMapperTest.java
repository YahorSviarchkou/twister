package com.twister.persistence.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.persistence.entity.AuditableEntity;
import com.twister.persistence.entity.reference.SpareEntity;
import com.twister.persistence.mapper.reference.CountryRepositoryMapper;
import com.twister.persistence.mapper.reference.ServiceTypeRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareBrandRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareRepositoryMapper;
import com.twister.persistence.mapper.reference.SpareTypeRepositoryMapper;
import com.twister.persistence.vehicle.VehicleBrandRepositoryMapper;
import com.twister.persistence.vehicle.VehicleEntity;
import com.twister.persistence.vehicle.VehicleRepositoryMapper;
import com.twister.persistence.vehicle.VehicleTypeRepositoryMapper;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class RepositoryMapperTest {

    // toEntity leaves creation audit to JPA auditing, so it is compared separately from the other values.
    private static final String CREATION_AUDIT = "(.*\\.)?created(At|By)";

    private static AnnotationConfigApplicationContext context;

    @BeforeAll
    static void startContext() {
        context = MapperTestContext.start();
    }

    @AfterAll
    static void closeContext() {
        context.close();
    }

    static Stream<MapperCase<?, ?>> mappers() {
        return Stream.of(
                new MapperCase<>(CountryRepositoryMapper.class, EntityFixtures::country, DomainFixtures::country),
                new MapperCase<>(
                        ServiceTypeRepositoryMapper.class, EntityFixtures::serviceType, DomainFixtures::serviceType),
                new MapperCase<>(
                        SpareBrandRepositoryMapper.class, EntityFixtures::spareBrand, DomainFixtures::spareBrand),
                new MapperCase<>(SpareTypeRepositoryMapper.class, EntityFixtures::spareType, DomainFixtures::spareType),
                new MapperCase<>(SpareRepositoryMapper.class, EntityFixtures::spare, DomainFixtures::spare),
                new MapperCase<>(
                        VehicleBrandRepositoryMapper.class, EntityFixtures::vehicleBrand, DomainFixtures::vehicleBrand),
                new MapperCase<>(
                        VehicleTypeRepositoryMapper.class, EntityFixtures::vehicleType, DomainFixtures::vehicleType),
                // The vehicle has no audit fields, so its entity gets them from JPA auditing only.
                new MapperCase<>(
                        VehicleRepositoryMapper.class,
                        EntityFixtures::vehicle,
                        DomainFixtures::vehicle,
                        EntityFixtures::unauditedVehicle));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mappers")
    <E extends AuditableEntity, D> void mapsEveryValueToDomain(MapperCase<E, D> mapping) {
        D actual = context.getBean(mapping.type()).toDomain(mapping.entity().get());

        assertThat(actual).usingRecursiveComparison().isEqualTo(mapping.domain().get());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mappers")
    <E extends AuditableEntity, D> void mapsValuesToEntityExceptCreationAudit(MapperCase<E, D> mapping) {
        E actual = context.getBean(mapping.type()).toEntity(mapping.domain().get());

        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFieldsMatchingRegexes(CREATION_AUDIT)
                .isEqualTo(mapping.entityFromDomain().get());
        assertNoCreationAudit(actual);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mappers")
    <E extends AuditableEntity, D> void mapsLists(MapperCase<E, D> mapping) {
        RepositoryMapper<E, D> mapper = context.getBean(mapping.type());

        assertThat(mapper.toDomains(List.of(mapping.entity().get())))
                .usingRecursiveComparison()
                .isEqualTo(List.of(mapping.domain().get()));
        assertThat(mapper.toEntities(List.of(mapping.domain().get())))
                .usingRecursiveComparison()
                .ignoringFieldsMatchingRegexes(CREATION_AUDIT)
                .isEqualTo(List.of(mapping.entityFromDomain().get()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mappers")
    <E extends AuditableEntity, D> void mapsNullToNull(MapperCase<E, D> mapping) {
        RepositoryMapper<E, D> mapper = context.getBean(mapping.type());

        assertThat(mapper.toDomain(null)).isNull();
        assertThat(mapper.toEntity(null)).isNull();
        assertThat(mapper.toDomains(null)).isNull();
        assertThat(mapper.toEntities(null)).isNull();
    }

    @Test
    void ignoresCreationAuditOfRelationsWithTheirOwnMapper() {
        SpareEntity spare = context.getBean(SpareRepositoryMapper.class).toEntity(DomainFixtures.spare());
        VehicleEntity vehicle = context.getBean(VehicleRepositoryMapper.class).toEntity(DomainFixtures.vehicle());

        Stream.of(spare.getType(), spare.getBrand(), spare.getCountry(), vehicle.getType(), vehicle.getBrand())
                .forEach(RepositoryMapperTest::assertNoCreationAudit);
    }

    private static void assertNoCreationAudit(AuditableEntity entity) {
        assertThat(entity.getCreatedAt()).isNull();
        assertThat(entity.getCreatedBy()).isNull();
    }

    /**
     * @param entityFromDomain what {@code toEntity} gives for the domain value, apart from the creation audit
     */
    private record MapperCase<E extends AuditableEntity, D>(
            Class<? extends RepositoryMapper<E, D>> type,
            Supplier<E> entity,
            Supplier<D> domain,
            Supplier<E> entityFromDomain) {

        MapperCase(Class<? extends RepositoryMapper<E, D>> type, Supplier<E> entity, Supplier<D> domain) {
            this(type, entity, domain, entity);
        }

        @Override
        public String toString() {
            return type.getSimpleName();
        }
    }
}
