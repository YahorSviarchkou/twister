package com.twister.persistence.vehicle;

import com.twister.persistence.repository.reference.ReferenceRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VehicleTypeRepository extends ReferenceRepository<VehicleTypeEntity> {}
