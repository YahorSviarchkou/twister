package com.twister.persistence.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link VehicleDao} on the {@code vehicles} table. A save copies the vehicle into the stored row, so its audit fields
 * stay, refuses a copy read before the last change, and flushes at once, like {@link com.twister.persistence.customer.JpaCustomerDao}.
 */
public class JpaVehicleDao implements VehicleDao {

    private static final Sort BY_NAME = Sort.by("name", "id");

    private final VehicleRepository repository;
    private final VehicleRepositoryMapper mapper;

    public JpaVehicleDao(VehicleRepository repository, VehicleRepositoryMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Vehicle> findById(VehicleId id) {
        return repository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> find(VehicleFilter filter) {
        return repository.findAll(VehicleSpecification.search(filter), BY_NAME).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public Vehicle save(Vehicle vehicle) {
        Optional<VehicleEntity> stored = repository.findById(vehicle.id().value());
        if (vehicle.version() != stored.map(VehicleEntity::getVersion).orElse(0L)) {
            throw new StaleDataException("vehicle", vehicle.id());
        }
        stored.ifPresent(entity -> mapper.update(vehicle, entity));
        try {
            return mapper.toDomain(repository.saveAndFlush(stored.orElseGet(() -> mapper.toEntity(vehicle))));
        } catch (OptimisticLockingFailureException e) {
            throw new StaleDataException("vehicle", vehicle.id());
        }
    }
}
