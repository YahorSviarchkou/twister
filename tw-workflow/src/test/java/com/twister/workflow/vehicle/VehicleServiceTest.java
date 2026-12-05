package com.twister.workflow.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.twister.domain.reference.Country;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.service.reference.CountryService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    private static final Long ID = 1L;
    private static final String NAME = "TEST";

    @Mock
    private VehicleDao vehicleDao;

    @Mock
    private VehicleTypeService vehicleTypeService;

    @Mock
    private VehicleBrandService vehicleBrandService;

    @Mock
    private CountryService countryService;

    @InjectMocks
    private VehicleService vehicleService;

    @Captor
    private ArgumentCaptor<Vehicle> vehicleCaptor;

    @Test
    void getVehicleByIdReturnsTheStoredVehicle() {
        Vehicle vehicle = vehicle(ID, null);
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(vehicle));

        assertEquals(vehicle, vehicleService.getVehicleById(ID));
    }

    @Test
    void getVehicleByIdFailsForAnUnknownId() {
        when(vehicleDao.findById(ID)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> vehicleService.getVehicleById(ID));
    }

    @Test
    void findVehiclesPassesTheFilterOn() {
        var filter = new VehicleFilter(null, "STELS", null, ID, null, null);
        List<Vehicle> found = List.of(vehicle(ID, NAME));
        when(vehicleDao.find(filter)).thenReturn(found);

        assertEquals(found, vehicleService.findVehicles(filter));
    }

    @Test
    void createSavesANewVehicle() {
        Vehicle creating = vehicle(5L, NAME);
        Vehicle saved = vehicle(ID, NAME);
        when(vehicleDao.findByName(NAME)).thenReturn(Optional.empty());
        when(vehicleDao.save(creating)).thenReturn(saved);

        Vehicle result = vehicleService.create(creating);

        assertEquals(saved, result);
        assertEquals(null, creating.getId());
    }

    @Test
    void createRejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> vehicleService.create(null));

        verify(vehicleDao, never()).save(any());
    }

    @Test
    void createRejectsATakenName() {
        when(vehicleDao.findByName(NAME)).thenReturn(Optional.of(vehicle(ID, NAME)));

        assertThrows(IllegalArgumentException.class, () -> vehicleService.create(vehicle(null, NAME)));

        verify(vehicleDao, never()).save(any());
    }

    @Test
    void updateCopiesEveryFieldThatIsSet() {
        var type = new VehicleType();
        type.setId(ID);
        var brand = new VehicleBrand();
        brand.setId(ID);
        Country country = Country.builder().id(ID).build();
        Vehicle updating = vehicle(ID, NAME);
        updating.setModel("STELS");
        updating.setDescription("city bike");
        updating.setSku("xxyyzz");
        updating.setUrl("www.vehicle.com");
        updating.setIssueYear(2026);
        updating.setType(type);
        updating.setBrand(brand);
        updating.setCountry(country);
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(vehicle(ID, "EXISTED")));
        when(vehicleTypeService.getById(ID)).thenReturn(type);
        when(vehicleBrandService.getById(ID)).thenReturn(brand);
        when(countryService.getById(ID)).thenReturn(country);

        vehicleService.update(updating);

        verify(vehicleDao).save(vehicleCaptor.capture());
        Vehicle result = vehicleCaptor.getValue();
        assertEquals(NAME, result.getName());
        assertEquals("STELS", result.getModel());
        assertEquals("city bike", result.getDescription());
        assertEquals("xxyyzz", result.getSku());
        assertEquals("www.vehicle.com", result.getUrl());
        assertEquals(2026, result.getIssueYear());
        assertEquals(type, result.getType());
        assertEquals(brand, result.getBrand());
        assertEquals(country, result.getCountry());
    }

    @Test
    void updateKeepsFieldsThatAreNotSet() {
        Vehicle existed = vehicle(ID, "EXISTED");
        existed.setModel("STELS");
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(existed));

        vehicleService.update(vehicle(ID, null));

        verify(vehicleDao).save(vehicleCaptor.capture());
        assertEquals("EXISTED", vehicleCaptor.getValue().getName());
        assertEquals("STELS", vehicleCaptor.getValue().getModel());
    }

    @Test
    void updateRejectsNullAndMissingId() {
        assertThrows(IllegalArgumentException.class, () -> vehicleService.update(null));
        assertThrows(IllegalArgumentException.class, () -> vehicleService.update(vehicle(null, NAME)));

        verify(vehicleDao, never()).save(any());
    }

    private static Vehicle vehicle(Long id, String name) {
        var vehicle = new Vehicle();
        vehicle.setId(id);
        vehicle.setName(name);
        return vehicle;
    }
}
