package com.twister.workflow.dao.reference;

class InMemorySpareDaoTest extends SpareDaoContract {

    @Override
    protected SpareDao spares() {
        return new InMemorySpareDao();
    }
}
