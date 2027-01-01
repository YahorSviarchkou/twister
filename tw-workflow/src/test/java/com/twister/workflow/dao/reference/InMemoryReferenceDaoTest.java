package com.twister.workflow.dao.reference;

import com.twister.domain.reference.ServiceType;

class InMemoryReferenceDaoTest extends ReferenceDaoContract {

    @Override
    protected ReferenceDao<ServiceType> references() {
        return new InMemoryReferenceDao<>();
    }
}
