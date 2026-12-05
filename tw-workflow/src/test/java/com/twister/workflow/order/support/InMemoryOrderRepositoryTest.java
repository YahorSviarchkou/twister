package com.twister.workflow.order.support;

import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.order.OrderRepositoryContract;

/** The fake the scenarios run on keeps the same contract as the storage adapter. */
class InMemoryOrderRepositoryTest extends OrderRepositoryContract {

    @Override
    protected OrderRepository repository() {
        return new InMemoryOrderRepository();
    }
}
