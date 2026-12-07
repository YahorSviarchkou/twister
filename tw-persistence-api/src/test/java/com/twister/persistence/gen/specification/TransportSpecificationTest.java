package com.twister.persistence.gen.specification;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.entity.reference.CountryEntity;
import com.twister.persistence.entity.reference.TransportBrandEntity;
import com.twister.persistence.entity.reference.TransportEntity;
import com.twister.persistence.entity.reference.TransportTypeEntity;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.reference.CountryRepository;
import com.twister.persistence.repository.reference.TransportBrandRepository;
import com.twister.persistence.repository.reference.TransportRepository;
import com.twister.persistence.repository.reference.TransportTypeRepository;
import com.twister.persistence.repository.specification.TransportSpecification;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.context.TestConstructor;

@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@SqliteJpaTest
class TransportSpecificationTest {

    private final TransportRepository transportRepository;
    private final TransportBrandRepository brandRepository;
    private final TransportTypeRepository typeRepository;
    private final CountryRepository countryRepository;
    private final CustomerRepository customerRepository;

    private Relations matching;
    private Relations other;
    private TransportEntity target;

    @BeforeEach
    void setUp() {
        other = saveRelations("Other");
        matching = saveRelations("Matching");
        target = transportRepository.save(matchingTransport());
    }

    @ParameterizedTest
    @EnumSource
    void shouldFindOnlyTarget_WhenFilteringBySingleField(FilterField field) {
        saveDecoy(field);
        FilterBuilder filter = new FilterBuilder();
        field.select.accept(filter, target);

        assertThat(search(filter.build())).containsExactly(target.getId());
    }

    @Test
    void shouldFindOnlyTarget_WhenFilteringByAllFields() {
        FilterBuilder filter = new FilterBuilder();
        for (FilterField field : FilterField.values()) {
            saveDecoy(field);
            field.select.accept(filter, target);
        }

        assertThat(search(filter.build())).containsExactly(target.getId());
    }

    @Test
    void shouldFindEverything_WhenFilterIsEmpty() {
        List<UUID> expected = new ArrayList<>(List.of(target.getId()));
        for (FilterField field : FilterField.values()) {
            expected.add(saveDecoy(field).getId());
        }
        // An unconditional inner join would drop this one.
        TransportEntity withoutRelations = transportRepository.save(TransportEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("Bare")
                .build());
        expected.add(withoutRelations.getId());

        assertThat(search(new FilterBuilder().build())).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void textFiltersIgnoreCaseInAnyAlphabetAndTakeWildcardsLiterally() {
        TransportEntity bike = transportRepository.save(TransportEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("Велосипед Stels Ёж")
                .model("Навигатор-Ё")
                .build());
        TransportEntity wildcards = transportRepository.save(TransportEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("Велосипед_100%")
                .build());

        FilterBuilder byName = new FilterBuilder();
        byName.name("велосипед STELS еж");
        assertThat(search(byName.build())).containsExactly(bike.getId());
        byName.name("ВЕЛОСИПЕД");
        assertThat(search(byName.build())).containsExactlyInAnyOrder(bike.getId(), wildcards.getId());
        byName.name("д_");
        assertThat(search(byName.build())).containsExactly(wildcards.getId());
        byName.name("%");
        assertThat(search(byName.build())).containsExactly(wildcards.getId());
        FilterBuilder byModel = new FilterBuilder();
        byModel.model("НАВИГАТОР-е");
        assertThat(search(byModel.build())).containsExactly(bike.getId());
    }

    private List<UUID> search(VehicleFilter filter) {
        return transportRepository.findAll(TransportSpecification.search(filter)).stream()
                .map(TransportEntity::getId)
                .toList();
    }

    private TransportEntity matchingTransport() {
        return TransportEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("City Cruiser")
                .model("Urban-X200")
                .issueYear(2022)
                .brand(matching.brand())
                .type(matching.type())
                .country(matching.country())
                .build();
    }

    private TransportEntity saveDecoy(FilterField field) {
        TransportEntity decoy = matchingTransport();
        // Names are unique; this one still matches the name filter.
        decoy.setName("City Cruiser " + field);
        field.differ.accept(decoy, other);
        return transportRepository.save(decoy);
    }

    private Relations saveRelations(String name) {
        return new Relations(
                brandRepository.save(TransportBrandEntity.builder().name(name).build()),
                typeRepository.save(TransportTypeEntity.builder().name(name).build()),
                countryRepository.save(CountryEntity.builder().name(name).build()),
                customerRepository
                        .save(CustomerEntity.builder()
                                .id(UUID.randomUUID())
                                .surname(name)
                                .name(name)
                                .patronymic(name)
                                .build())
                        .getId());
    }

    private record Relations(TransportBrandEntity brand, TransportTypeEntity type, CountryEntity country, UUID owner) {}

    @RequiredArgsConstructor
    private enum FilterField {
        // Text filters are inner substrings in another case, to need both wildcards and both lowercase conversions.
        NAME((decoy, other) -> decoy.setName("Mountain Bike"), (filter, target) -> filter.name("tY cRu")),
        MODEL((decoy, other) -> decoy.setModel("Trail-300"), (filter, target) -> filter.model("aN-x2")),
        ISSUE_YEAR((decoy, other) -> decoy.setIssueYear(2021), (filter, target) -> filter.issueYear(2022)),
        BRAND(
                (decoy, other) -> decoy.setBrand(other.brand()),
                (filter, target) -> filter.brandId(target.getBrand().getId())),
        VEHICLE_TYPE(
                (decoy, other) -> decoy.setType(other.type()),
                (filter, target) -> filter.vehicleTypeId(target.getType().getId())),
        COUNTRY(
                (decoy, other) -> decoy.setCountry(other.country()),
                (filter, target) -> filter.countryId(target.getCountry().getId())),
        OWNER(
                (decoy, other) -> decoy.setOwnerId(other.owner()),
                (filter, target) -> filter.owner(new CustomerId(target.getOwnerId())));

        private final BiConsumer<TransportEntity, Relations> differ;
        private final BiConsumer<FilterBuilder, TransportEntity> select;
    }

    /** {@link VehicleFilter} has no builder; this one lets each filter field set only its own value. */
    private static final class FilterBuilder {

        private String name;
        private String model;
        private Long brandId;
        private Long vehicleTypeId;
        private Integer issueYear;
        private Long countryId;
        private CustomerId owner;

        void name(String value) {
            name = value;
        }

        void model(String value) {
            model = value;
        }

        void brandId(Long value) {
            brandId = value;
        }

        void vehicleTypeId(Long value) {
            vehicleTypeId = value;
        }

        void issueYear(Integer value) {
            issueYear = value;
        }

        void countryId(Long value) {
            countryId = value;
        }

        void owner(CustomerId value) {
            owner = value;
        }

        VehicleFilter build() {
            return new VehicleFilter(name, model, brandId, vehicleTypeId, issueYear, countryId, owner);
        }
    }
}
