package com.twister.persistence.mapper;

import com.twister.domain.AuditableModel;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Country;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.reference.Spare;
import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import java.math.BigDecimal;
import java.time.Instant;

/** Repeats the values of {@link EntityFixtures}, so that no mapper produces its own expected value. */
final class DomainFixtures {

    private DomainFixtures() {}

    static Country country() {
        return audited(
                11,
                Country.builder().id(11L).name("Germany").description("Origin").build());
    }

    static SpareType spareType() {
        return audited(
                12,
                SpareType.builder()
                        .id(12L)
                        .name("Brake")
                        .description("Braking parts")
                        .build());
    }

    static SpareBrand spareBrand() {
        return audited(
                13,
                SpareBrand.builder()
                        .id(13L)
                        .name("Magura")
                        .description("Hydraulics")
                        .build());
    }

    static VehicleType vehicleType() {
        VehicleType type = new VehicleType();
        type.setId(14L);
        type.setName("Bicycle");
        type.setDescription("Two wheels");
        return audited(14, type);
    }

    static VehicleBrand vehicleBrand() {
        VehicleBrand brand = new VehicleBrand();
        brand.setId(15L);
        brand.setName("Cube");
        brand.setDescription("Bike maker");
        return audited(15, brand);
    }

    static ServiceType serviceType() {
        return audited(
                16,
                ServiceType.builder()
                        .id(16L)
                        .name("Bleeding")
                        .description("Brake bleeding")
                        .price(new BigDecimal("25.00"))
                        .version(3)
                        .build());
    }

    static Spare spare() {
        return audited(
                21,
                Spare.builder()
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
                        .version(4)
                        .build());
    }

    static Vehicle vehicle() {
        return new Vehicle(
                new VehicleId(EntityFixtures.VEHICLE_ID),
                new CustomerId(EntityFixtures.OWNER_ID),
                "City bike",
                "Blue frame",
                "Town Pro",
                2022,
                vehicleType(),
                vehicleBrand(),
                "WTU 22-A",
                "Blue",
                0);
    }

    private static <T extends AuditableModel> T audited(long id, T model) {
        model.setCreatedAt(Instant.parse("2026-01-01T10:00:00Z").plusSeconds(id));
        model.setCreatedBy("creator-" + id);
        model.setUpdatedAt(Instant.parse("2026-02-02T12:00:00Z").plusSeconds(id));
        model.setUpdatedBy("editor-" + id);
        return model;
    }
}
