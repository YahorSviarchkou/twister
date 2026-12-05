package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.SubjectId;

/**
 * The front desk takes a vehicle in for repair.
 *
 * @param subjectId the vehicle; the order knows it only by id (see tw-docs/adr/0005)
 * @param complaint what the customer says is wrong
 */
public record AcceptOrder(CustomerId customerId, SubjectId subjectId, String complaint) {}
