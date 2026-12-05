package com.twister.workflow.order.support;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.workflow.customer.InMemoryCustomerDao;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.OrderQueriesContract;
import com.twister.workflow.order.OrderRepository;

/** The fake the scenarios and view models read from keeps the same contract as the storage adapter. */
class InMemoryOrderQueriesTest extends OrderQueriesContract {

    private final InMemoryOrderRepository orders = new InMemoryOrderRepository();
    private final InMemoryCustomerDao customers = new InMemoryCustomerDao();
    private final InMemoryOrderQueries queries = new InMemoryOrderQueries(orders, customers);

    @Override
    protected void start() {
        // JUnit creates a new instance, so new fakes, for every test.
    }

    @Override
    protected OrderRepository orders() {
        return orders;
    }

    @Override
    protected OrderQueries queries() {
        return queries;
    }

    @Override
    protected void storeUser(UserId id, String displayName) {
        queries.nameUser(id, displayName);
    }

    @Override
    protected void storeCustomer(Customer customer) {
        customers.save(customer);
    }

    @Override
    protected void storeServiceType(long id, String name) {
        queries.nameServiceType(id, name);
    }

    @Override
    protected void storeSpare(long id, String name) {
        queries.nameSpare(id, name);
    }
}
