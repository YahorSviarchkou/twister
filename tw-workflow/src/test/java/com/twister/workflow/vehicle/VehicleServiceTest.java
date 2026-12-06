package com.twister.workflow.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Country;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.service.reference.CountryService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    private static final Long REFERENCE_ID = 1L;
    private static final VehicleId ID = VehicleId.newId();
    private static final CustomerId OWNER = CustomerId.newId();
    private static final String NAME = "TEST";

    @Mock
    private VehicleDao vehicleDao;

    @Mock
    private CountryService countryService;

    private final InMemoryReferenceDao<VehicleType> types = new InMemoryReferenceDao<>();
    private final InMemoryReferenceDao<VehicleBrand> brands = new InMemoryReferenceDao<>();
    private VehicleService vehicleService;

    @Captor
    private ArgumentCaptor<Vehicle> vehicleCaptor;

    @BeforeEach
    void createService() {
        vehicleService = new VehicleService(vehicleDao, types, brands, countryService);
    }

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
        var filter = new VehicleFilter(null, "STELS", null, REFERENCE_ID, null, null, OWNER);
        List<Vehicle> found = List.of(vehicle(ID, NAME));
        when(vehicleDao.find(filter)).thenReturn(found);

        assertEquals(found, vehicleService.findVehicles(filter));
    }

    @Test
    void updateCopiesEveryFieldThatIsSet() {
        var type = types.save(new VehicleType());
        var brand = brands.save(new VehicleBrand());
        Country country = Country.builder().id(REFERENCE_ID).build();
        var updating = new Vehicle(
                ID,
                CustomerId.newId(),
                NAME,
                "city bike",
                "STELS",
                2026,
                type,
                brand,
                country,
                "xxyyzz",
                "www.vehicle.com");
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(vehicle(ID, "EXISTED")));
        when(countryService.getById(REFERENCE_ID)).thenReturn(country);

        vehicleService.update(updating);

        verify(vehicleDao).save(vehicleCaptor.capture());
        assertEquals(
                new Vehicle(
                        ID, OWNER, NAME, "city bike", "STELS", 2026, type, brand, country, "xxyyzz", "www.vehicle.com"),
                vehicleCaptor.getValue());
    }

    @Test
    void updateKeepsFieldsThatAreNotSet() {
        var existed = new Vehicle(ID, OWNER, "EXISTED", null, "STELS", null, null, null, null, null, null);
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(existed));

        vehicleService.update(vehicle(ID, null));

        verify(vehicleDao).save(vehicleCaptor.capture());
        assertEquals(existed, vehicleCaptor.getValue());
    }

    @Test
    void updateKeepsItsOwnName() {
        Vehicle existed = vehicle(ID, NAME);
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(existed));
        when(vehicleDao.findByName(NAME)).thenReturn(Optional.of(existed));

        vehicleService.update(vehicle(ID, NAME));

        verify(vehicleDao).save(existed);
    }

    @Test
    void updateRejectsTheNameOfAnotherVehicle() {
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(vehicle(ID, "EXISTED")));
        when(vehicleDao.findByName(NAME)).thenReturn(Optional.of(vehicle(VehicleId.newId(), NAME)));

        assertThrows(IllegalArgumentException.class, () -> vehicleService.update(vehicle(ID, NAME)));

        verify(vehicleDao, never()).save(any());
    }

    @Test
    void updateRejectsATypeThatIsNotStored() {
        when(vehicleDao.findById(ID)).thenReturn(Optional.of(vehicle(ID, "EXISTED")));
        var type = new VehicleType();
        type.setId(99L);
        var changes = new Vehicle(ID, OWNER, null, null, null, null, type, null, null, null, null);

        assertThrows(NoSuchElementException.class, () -> vehicleService.update(changes));

        verify(vehicleDao, never()).save(any());
    }

    @Test
    void updateRejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> vehicleService.update(null));

        verify(vehicleDao, never()).save(any());
    }

    private static Vehicle vehicle(VehicleId id, String name) {
        return new Vehicle(id, OWNER, name, null, null, null, null, null, null, null, null);
    }
}
