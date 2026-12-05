package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.workflow.service.reference.CountryService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleService {

    private final VehicleDao vehicleDao;
    private final VehicleTypeService vehicleTypeService;
    private final VehicleBrandService vehicleBrandService;
    private final CountryService countryService;

    public Vehicle getVehicleById(Long id) {
        return vehicleDao.findById(id).orElseThrow(() -> new NoSuchElementException("Vehicle not found by id: " + id));
    }

    public List<Vehicle> findVehicles(VehicleFilter filter) {
        return vehicleDao.find(filter);
    }

    public Vehicle create(Vehicle vehicle) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle not exist for creating");
        }

        log.info("Creating vehicle");
        updateNotNull(vehicle, vehicle);

        vehicle.setId(null);
        Vehicle dbVehicle = vehicleDao.save(vehicle);
        log.info("Vehicle successfully created with id: {}", dbVehicle.getId());
        return dbVehicle;
    }

    public void update(Vehicle vehicle) {
        if (vehicle == null || vehicle.getId() == null) {
            throw new IllegalArgumentException("Vehicle not exist for updating");
        }

        log.info("Updating vehicle with id: {}", vehicle.getId());
        Vehicle dbVehicle = getVehicleById(vehicle.getId());
        updateNotNull(vehicle, dbVehicle);

        vehicleDao.save(dbVehicle);
        log.info("Vehicle with id: {}, successfully updated", vehicle.getId());
    }

    private void updateNotNull(Vehicle source, Vehicle target) {
        Optional.ofNullable(source.getName()).ifPresent(name -> {
            if (vehicleDao.findByName(name).isPresent()) {
                throw new IllegalArgumentException("Vehicle with name: " + name + ", already exist");
            }
            target.setName(name);
        });
        Optional.ofNullable(source.getModel()).ifPresent(target::setModel);
        Optional.ofNullable(source.getDescription()).ifPresent(target::setDescription);
        Optional.ofNullable(source.getSku()).ifPresent(target::setSku);
        Optional.ofNullable(source.getUrl()).ifPresent(target::setUrl);
        Optional.ofNullable(source.getIssueYear()).ifPresent(target::setIssueYear);

        Optional.ofNullable(source.getType())
                .map(type -> vehicleTypeService.getById(type.getId()))
                .ifPresent(target::setType);
        Optional.ofNullable(source.getBrand())
                .map(brand -> vehicleBrandService.getById(brand.getId()))
                .ifPresent(target::setBrand);
        Optional.ofNullable(source.getCountry())
                .map(country -> countryService.getById(country.getId()))
                .ifPresent(target::setCountry);
    }
}
