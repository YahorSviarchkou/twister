package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.service.reference.CountryService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Reads and edits vehicles; new vehicles are registered through {@link RegisterVehicleHandler}. */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleService {

    private final VehicleDao vehicleDao;
    private final ReferenceDao<VehicleType> vehicleTypes;
    private final ReferenceDao<VehicleBrand> vehicleBrands;
    private final CountryService countryService;

    public Vehicle getVehicleById(VehicleId id) {
        return vehicleDao.findById(id).orElseThrow(() -> new NoSuchElementException("Vehicle not found by id: " + id));
    }

    public List<Vehicle> findVehicles(VehicleFilter filter) {
        return vehicleDao.find(filter);
    }

    /**
     * Changes the stored vehicle with the same id; {@code null} values keep what is stored. The owner is kept too: a
     * vehicle does not change hands by an edit.
     */
    public void update(Vehicle changes) {
        if (changes == null) {
            throw new IllegalArgumentException("Vehicle not exist for updating");
        }

        log.info("Updating vehicle with id: {}", changes.id());
        Vehicle stored = getVehicleById(changes.id());
        if (changes.name() != null
                && vehicleDao
                        .findByName(changes.name())
                        .filter(other -> !other.id().equals(stored.id()))
                        .isPresent()) {
            throw new IllegalArgumentException("Vehicle with name: " + changes.name() + ", already exist");
        }

        vehicleDao.save(new Vehicle(
                stored.id(),
                stored.owner(),
                orStored(changes.name(), stored.name()),
                orStored(changes.description(), stored.description()),
                orStored(changes.model(), stored.model()),
                orStored(changes.issueYear(), stored.issueYear()),
                resolved(changes.type(), stored.type(), type -> stored(vehicleTypes, type.getId())),
                resolved(changes.brand(), stored.brand(), brand -> stored(vehicleBrands, brand.getId())),
                resolved(changes.country(), stored.country(), country -> countryService.getById(country.getId())),
                orStored(changes.sku(), stored.sku()),
                orStored(changes.url(), stored.url())));
        log.info("Vehicle with id: {}, successfully updated", changes.id());
    }

    private static <T> T orStored(T value, T stored) {
        return value == null ? stored : value;
    }

    private static <T> T stored(ReferenceDao<T> references, Long id) {
        return references
                .findById(id)
                .orElseThrow(() -> new NoSuchElementException("Reference not found by id: " + id));
    }

    /** A changed reference is loaded again, so that only stored reference data is linked. */
    private static <T> T resolved(T value, T stored, Function<T, T> load) {
        return value == null ? stored : load.apply(value);
    }
}
