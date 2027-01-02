package com.twister.persistence.vehicle;

import com.twister.domain.vehicle.VehicleBrand;
import com.twister.persistence.mapper.AuditableRepositoryMapper;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;

// The domain class has no builder of its own, only the abstract one of Reference, which MapStruct cannot use.
@Mapper(componentModel = "spring", builder = @Builder(disableBuilder = true))
public interface VehicleBrandRepositoryMapper extends AuditableRepositoryMapper<VehicleBrandEntity, VehicleBrand> {}
