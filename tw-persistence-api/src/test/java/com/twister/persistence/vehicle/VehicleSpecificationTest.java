package com.twister.persistence.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.repository.CustomerRepository;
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
class VehicleSpecificationTest {

    private final VehicleRepository repository;
    private final VehicleBrandRepository brandRepository;
    private final VehicleTypeRepository typeRepository;
    private final CustomerRepository customerRepository;

    private Relations matching;
    private Relations other;
    private VehicleEntity target;

    @BeforeEach
    void setUp() {
        other = saveRelations("Other");
        matching = saveRelations("Matching");
        target = repository.save(matchingVehicle());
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
        VehicleEntity withoutRelations = repository.save(VehicleEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("Bare")
                .build());
        expected.add(withoutRelations.getId());

        assertThat(search(new FilterBuilder().build())).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void textFiltersIgnoreCaseInAnyAlphabetAndTakeWildcardsLiterally() {
        VehicleEntity bike = repository.save(VehicleEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("Велосипед Stels Ёж")
                .model("Навигатор-Ё")
                .build());
        VehicleEntity wildcards = repository.save(VehicleEntity.builder()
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
        return repository.findAll(VehicleSpecification.search(filter)).stream()
                .map(VehicleEntity::getId)
                .toList();
    }

    private VehicleEntity matchingVehicle() {
        return VehicleEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(matching.owner())
                .name("City Cruiser")
                .model("Urban-X200")
                .issueYear(2022)
                .brand(matching.brand())
                .type(matching.type())
                .serialNumber("WTU-12 345 A")
                .build();
    }

    private VehicleEntity saveDecoy(FilterField field) {
        VehicleEntity decoy = matchingVehicle();
        field.differ.accept(decoy, other);
        return repository.save(decoy);
    }

    private Relations saveRelations(String name) {
        return new Relations(
                brandRepository.save(VehicleBrandEntity.builder().name(name).build()),
                typeRepository.save(VehicleTypeEntity.builder().name(name).build()),
                customerRepository
                        .save(CustomerEntity.builder()
                                .id(UUID.randomUUID())
                                .surname(name)
                                .name(name)
                                .patronymic(name)
                                .build())
                        .getId());
    }

    private record Relations(VehicleBrandEntity brand, VehicleTypeEntity type, UUID owner) {}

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
        SERIAL_NUMBER(
                (decoy, other) -> decoy.setSerialNumber("WTU-99 999 A"),
                (filter, target) -> filter.serialNumber("tu 123-45a")),
        OWNER(
                (decoy, other) -> decoy.setOwnerId(other.owner()),
                (filter, target) -> filter.owner(new CustomerId(target.getOwnerId())));

        private final BiConsumer<VehicleEntity, Relations> differ;
        private final BiConsumer<FilterBuilder, VehicleEntity> select;
    }

    /** {@link VehicleFilter} has no builder; this one lets each filter field set only its own value. */
    private static final class FilterBuilder {

        private String name;
        private String model;
        private Long brandId;
        private Long vehicleTypeId;
        private Integer issueYear;
        private String serialNumber;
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

        void serialNumber(String value) {
            serialNumber = value;
        }

        void owner(CustomerId value) {
            owner = value;
        }

        VehicleFilter build() {
            return new VehicleFilter(name, model, brandId, vehicleTypeId, issueYear, serialNumber, owner);
        }
    }
}
