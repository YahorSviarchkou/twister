package com.twister.persistence.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.persistence.entity.reference.TransportEntity;
import com.twister.persistence.mapper.reference.TransportRepositoryMapper;
import com.twister.persistence.repository.reference.TransportRepository;
import com.twister.persistence.repository.specification.TransportSpecification;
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

    private static final Sort BY_NAME = Sort.by("name");

    private final TransportRepository repository;
    private final TransportRepositoryMapper mapper;

    public JpaVehicleDao(TransportRepository repository, TransportRepositoryMapper mapper) {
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
    public Optional<Vehicle> findByName(String name) {
        return repository.findByName(name).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Vehicle> find(VehicleFilter filter) {
        return repository.findAll(TransportSpecification.search(filter), BY_NAME).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public Vehicle save(Vehicle vehicle) {
        TransportEntity entity = repository
                .findById(vehicle.id().value())
                .map(stored -> {
                    mapper.update(vehicle, stored);
                    return stored;
                })
                .orElseGet(() -> mapper.toEntity(vehicle));
        return mapper.toDomain(repository.saveAndFlush(entity));
    }
}
