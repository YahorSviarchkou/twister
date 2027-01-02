package com.twister.persistence.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link VehicleDao} on the {@code vehicles} table. A save copies the vehicle into the stored row, so its audit fields
 * and version stay, and flushes at once, like {@link com.twister.persistence.customer.JpaCustomerDao}.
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
        VehicleEntity entity = repository
                .findById(vehicle.id().value())
                .map(stored -> {
                    mapper.update(vehicle, stored);
                    return stored;
                })
                .orElseGet(() -> mapper.toEntity(vehicle));
        return mapper.toDomain(repository.saveAndFlush(entity));
    }
}
