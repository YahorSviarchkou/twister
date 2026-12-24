package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.SubjectId;

/**
 * The things orders are opened for, as the order knows them: by id only. The package of the vertical implements it,
 * so order code never depends on what a subject is (see tw-docs/adr/0005).
 */
public interface OrderSubjects {

    /** Whether a subject with this id is registered. */
    boolean exists(SubjectId id);

    /** Whether the subject is registered for this customer. */
    boolean belongsTo(SubjectId id, CustomerId customer);
}
