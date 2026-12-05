package com.twister.persistence.mapper.reference;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.persistence.entity.reference.TransportEntity;
import com.twister.persistence.mapper.RepositoryMapper;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** The vehicle has no audit fields: JPA auditing fills them in the entity. */
@Mapper(
        componentModel = "spring",
        uses = {CountryRepositoryMapper.class, TransportTypeRepositoryMapper.class, TransportBrandRepositoryMapper.class
        })
public interface TransportRepositoryMapper extends RepositoryMapper<TransportEntity, Vehicle> {

    @Mapping(target = "ownerId", source = "owner")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "updatedBy", ignore = true)
    @Mapping(target = "version", ignore = true)
    @Override
    TransportEntity toEntity(Vehicle domain);

    @Mapping(target = "owner", source = "ownerId")
    @Override
    Vehicle toDomain(TransportEntity entity);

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
