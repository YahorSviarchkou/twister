package com.twister.persistence.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.persistence.mapper.RepositoryMapper;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

/** The vehicle has no audit fields: JPA auditing fills them in the entity. */
@Mapper(
        componentModel = "spring",
        uses = {VehicleTypeRepositoryMapper.class, VehicleBrandRepositoryMapper.class})
public interface VehicleRepositoryMapper extends RepositoryMapper<VehicleEntity, Vehicle> {

    @Mapping(target = "ownerId", source = "owner")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "updatedBy", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Override
    VehicleEntity toEntity(Vehicle domain);

    @Mapping(target = "owner", source = "ownerId")
    @Override
    Vehicle toDomain(VehicleEntity entity);

    /** Copies the vehicle into a stored row, keeping its id, version and audit fields. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "ownerId", source = "owner")
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "updatedBy", ignore = true)
    void update(Vehicle domain, @MappingTarget VehicleEntity entity);

    default UUID fromVehicleId(VehicleId id) {
        return id == null ? null : id.value();
    }

    default VehicleId toVehicleId(UUID id) {
        return id == null ? null : new VehicleId(id);
    }

    default UUID fromCustomerId(CustomerId id) {
        return id == null ? null : id.value();
    }

    default CustomerId toCustomerId(UUID id) {
        return id == null ? null : new CustomerId(id);
    }
}
