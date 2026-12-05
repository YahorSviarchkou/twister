package com.twister.workflow.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.payload.CustomerFilter;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.service.CustomerService;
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
public class CustomerServiceTest {

    private static final CustomerId ID = CustomerId.newId();

    @Mock
    private CustomerDao customerDao;

    @InjectMocks
    private CustomerService customerService;

    @Captor
    private ArgumentCaptor<Customer> customerCaptor;

    @Test
    void testCreateCustomerWhenAllDataValid() {
        // Given
        Customer customer = new Customer(ID, "Doe", "John", "Jr.", "12345", null);
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.empty());
        when(customerDao.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        // Then
        customerService.create(customer);

        verify(customerDao, times(1)).save(customerCaptor.capture());
        assertEquals(customer, customerCaptor.getValue());
    }

    @Test
    void testCreateCustomerWhenDataIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.create(null));
    }

    @Test
    void testCreateCustomerWhenDataIsEmpty() {
        // Given
        Customer customer = new Customer(ID, null, null, null, null, null);
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.create(customer));
    }

    @Test
    void testCreateCustomerWhenOnlySomeNamesAreSet() {
        assertThrows(
                IllegalStateException.class,
                () -> customerService.create(new Customer(ID, "Doe", "John", " ", null, null)));
        assertThrows(
                IllegalStateException.class,
                () -> customerService.create(new Customer(ID, "Doe", "", "Jr.", null, null)));
        assertThrows(
                IllegalStateException.class,
                () -> customerService.create(new Customer(ID, "", "John", "Jr.", null, null)));
    }

    @Test
    void testCreateCustomerWhenIdIsTaken() {
        // Given
        Customer customer = new Customer(ID, "Doe", "John", "Jr.", "12345", null);
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.of(customer));
        // Then
        assertThrows(IllegalStateException.class, () -> customerService.create(customer));
        verify(customerDao, never()).save(any(Customer.class));
    }

    @Test
    void testUpdateCustomerWhenDataIsValid() {
        // Given
        Customer customer = new Customer(ID, "Doe", "John", null, null, "john@example.com");
        Customer dbCustomer = new Customer(ID, "Test", "Test", "Jr.", "12345", null);
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.of(dbCustomer));
        when(customerDao.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        // Then
        customerService.update(customer);

        verify(customerDao, times(1)).save(customerCaptor.capture());
        assertEquals(new Customer(ID, "Doe", "John", "Jr.", "12345", "john@example.com"), customerCaptor.getValue());
    }

    @Test
    void testFindCustomersPassesTheFilterOn() {
        // Given
        CustomerFilter filter = CustomerFilter.builder().surname("Doe").build();
        List<Customer> found = List.of(new Customer(ID, "Doe", "John", "Jr.", null, null));
        // When
        when(customerDao.find(filter)).thenReturn(found);
        // Then
        assertEquals(found, customerService.findCustomers(filter));
    }

    @Test
    void testUpdateCustomerWhenDataIsNull() {
        // Then
        assertThrows(IllegalArgumentException.class, () -> customerService.update(null));
    }

    @Test
    void testUpdateCustomerWhenCustomerIsUnknown() {
        // When
        when(customerDao.findById(ID)).thenReturn(Optional.empty());
        // Then
        assertThrows(
                NoSuchElementException.class,
                () -> customerService.update(new Customer(ID, "Doe", null, null, null, null)));
    }
}
