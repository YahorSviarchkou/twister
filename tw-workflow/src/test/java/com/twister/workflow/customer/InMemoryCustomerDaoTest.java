package com.twister.workflow.customer;

import com.twister.workflow.dao.CustomerDao;

class InMemoryCustomerDaoTest extends CustomerDaoContract {

    @Override
    protected CustomerDao customers() {
        return new InMemoryCustomerDao();
    }
}
