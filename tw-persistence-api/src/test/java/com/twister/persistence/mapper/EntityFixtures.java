package com.twister.persistence.mapper;

import com.twister.persistence.entity.AuditableEntity;
import com.twister.persistence.entity.reference.CountryEntity;
import com.twister.persistence.entity.reference.ServiceTypeEntity;
import com.twister.persistence.entity.reference.SpareBrandEntity;
import com.twister.persistence.entity.reference.SpareEntity;
import com.twister.persistence.entity.reference.SpareTypeEntity;
import com.twister.persistence.entity.reference.TransportBrandEntity;
import com.twister.persistence.entity.reference.TransportEntity;
import com.twister.persistence.entity.reference.TransportTypeEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Repeats the values of {@link DomainFixtures}, so that no mapper produces its own expected value. */
final class EntityFixtures {

    private EntityFixtures() {}

    static CountryEntity country() {
        return audited(
                11,
                CountryEntity.builder()
                        .id(11L)
                        .name("Germany")
                        .description("Origin")
                        .build());
    }

    static SpareTypeEntity spareType() {
        return audited(
                12,
                SpareTypeEntity.builder()
                        .id(12L)
                        .name("Brake")
                        .description("Braking parts")
                        .build());
    }

    static SpareBrandEntity spareBrand() {
        return audited(
                13,
                SpareBrandEntity.builder()
                        .id(13L)
                        .name("Magura")
                        .description("Hydraulics")
                        .build());
    }

    static TransportTypeEntity transportType() {
        return audited(
                14,
                TransportTypeEntity.builder()
                        .id(14L)
                        .name("Bicycle")
                        .description("Two wheels")
                        .build());
    }

    static TransportBrandEntity transportBrand() {
        return audited(
                15,
                TransportBrandEntity.builder()
                        .id(15L)
                        .name("Cube")
                        .description("Bike maker")
                        .build());
    }

    static ServiceTypeEntity serviceType() {
        return audited(
                16,
                ServiceTypeEntity.builder()
                        .id(16L)
                        .name("Bleeding")
                        .description("Brake bleeding")
                        .price(new BigDecimal("25.00"))
                        .build());
    }

    static SpareEntity spare() {
        return audited(
                21,
                SpareEntity.builder()
                        .id(21L)
                        .name("Brake pad")
                        .description("Front pad")
                        .model("MT-5")
                        .issueYear(2023)
                        .type(spareType())
                        .brand(spareBrand())
                        .country(country())
                        .sku("SP-21")
                        .url("https://example.com/spare")
                        .material("Ceramic")
                        .warehouseQuantity(7)
                        .price(new BigDecimal("19.90"))
                        .build());
    }

    static final UUID VEHICLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000022");
    static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000023");

    static TransportEntity transport() {
        return audited(22, unauditedTransport());
    }

    static TransportEntity unauditedTransport() {
        return TransportEntity.builder()
                .id(VEHICLE_ID)
                .ownerId(OWNER_ID)
                .name("City bike")
                .description("Blue frame")
                .model("Town Pro")
                .issueYear(2022)
                .type(transportType())
                .brand(transportBrand())
                .country(country())
                .sku("TR-22")
                .url("https://example.com/transport")
                .build();
    }

    private static <T extends AuditableEntity> T audited(long id, T entity) {
        entity.setCreatedAt(Instant.parse("2026-01-01T10:00:00Z").plusSeconds(id));
        entity.setCreatedBy("creator-" + id);
        entity.setUpdatedAt(Instant.parse("2026-02-02T12:00:00Z").plusSeconds(id));
        entity.setUpdatedBy("editor-" + id);
        return entity;
    }
}
