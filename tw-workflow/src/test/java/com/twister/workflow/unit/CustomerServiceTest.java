package com.twister.workflow.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.twister.domain.Customer;
import com.twister.domain.vehicle.Vehicle;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.service.CustomerService;
import com.twister.workflow.vehicle.VehicleService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
public class CustomerServiceTest {

    private static final Long ID = 1L;
    private static final Long VEHICLE_ID = 10L;

    @Mock
    private CustomerDao customerDao;

    @Mock
    private VehicleService vehicleService;

    @InjectMocks
    private CustomerService customerService;

    @Captor
    private ArgumentCaptor<Customer> customerCaptor;

    @Test
    void testCreateCustomerWhenAllDataValid() {
        // Given
        Customer customer = Customer.builder()
                .name("John")
                .surname("Doe")
                .patronymic("Jr.")
                .phone("12345")
                .build();
        // When
        when(customerDao.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        // Then
        customerService.create(customer);

        verify(customerDao, times(1)).save(customerCaptor.capture());
        Customer result = customerCaptor.getValue();
        assertEquals(customer, result);
    }

    @Test
    void testCreateCustomerWhenDataIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.create(null));
    }

    @Test
    void testCreateCustomerWhenDataIsEmpty() {
        // Given
        Customer customer = Customer.builder().build();
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.create(customer));
    }

    @Test
    void testCreateCustomerWhenVehiclesNotEmpty() {
        // Given
        Customer customer =
                Customer.builder().transportList(List.of(new Vehicle())).build();
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.create(customer));
    }

    @Test
    void testUpdateCustomerWhenDataIsValid() {
        // Given
        Customer customer =
                Customer.builder().id(ID).name("John").surname("Doe").build();
        Customer dbCustomer = Customer.builder()
                .id(ID)
                .name("Test")
                .surname("Test")
                .patronymic("Jr.")
                .phone("12345")
                .build();
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.of(dbCustomer));
        when(customerDao.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        // Then
        customerService.update(customer);

        verify(customerDao, times(1)).save(customerCaptor.capture());
        Customer result = customerCaptor.getValue();

        assertEquals(ID, result.getId());
        assertEquals(customer.getName(), result.getName());
        assertEquals(customer.getSurname(), result.getSurname());
        assertEquals(dbCustomer.getPatronymic(), result.getPatronymic());
        assertEquals(dbCustomer.getPhone(), result.getPhone());
    }

    @Test
    void testUpdateCustomerWhenDataIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.update(null));
    }

    @Test
    void testUpdateCustomerWhenIdIsNull() {
        // Given
        Customer customer = Customer.builder().build();
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.update(customer));
    }

    @Test
    void testUpdateCustomerWhenVehiclesNotEmpty() {
        // Given
        Customer customer =
                Customer.builder().id(ID).transportList(List.of(new Vehicle())).build();
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.update(customer));
    }

    @Test
    void testAddVehicleToCustomerWhenDataIsValid() {
        // Given
        Customer customer =
                Customer.builder().id(ID).transportList(new ArrayList<>()).build();
        Vehicle vehicle = vehicle(VEHICLE_ID);
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.of(customer));
        when(vehicleService.getVehicleById(VEHICLE_ID)).thenReturn(vehicle);
        when(customerDao.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        // Then
        customerService.addVehicle(ID, VEHICLE_ID);

        verify(customerDao, times(1)).save(customerCaptor.capture());
        Customer result = customerCaptor.getValue();

        assertEquals(1, result.getTransportList().size());
        assertEquals(vehicle, result.getTransportList().getFirst());
    }

    @Test
    void testAddVehicleToCustomerWhenVehicleAlreadyExist() {
        // Given
        Vehicle vehicle = vehicle(VEHICLE_ID);
        Customer customer =
                Customer.builder().id(ID).transportList(List.of(vehicle)).build();
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.of(customer));
        when(vehicleService.getVehicleById(VEHICLE_ID)).thenReturn(vehicle);
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.addVehicle(ID, VEHICLE_ID));

        verify(customerDao, times(0)).save(any(Customer.class));
    }

    @Test
    void testAddVehicleToCustomerWhenCustomerIdIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.addVehicle(null, VEHICLE_ID));
    }

    @Test
    void testAddVehicleToCustomerWhenVehicleIdIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.addVehicle(ID, null));
    }

    private static Vehicle vehicle(Long id) {
        var vehicle = new Vehicle();
        vehicle.setId(id);
        return vehicle;
    }
}
