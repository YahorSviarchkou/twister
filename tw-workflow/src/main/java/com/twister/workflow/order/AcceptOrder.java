package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.SubjectId;
import java.time.LocalDate;

/**
 * The front desk takes a vehicle in for repair.
 *
 * @param subjectId the vehicle; the order knows it only by id (see tw-docs/adr/0005)
 * @param complaint what the customer says is wrong
 * @param intake the condition of the vehicle and what was left with it, {@link IntakeNotes#NONE} if nothing was noted
 * @param dueDate the day the vehicle is promised back, in the workshop's calendar; not before today
 */
public record AcceptOrder(
        CustomerId customerId, SubjectId subjectId, String complaint, IntakeNotes intake, LocalDate dueDate) {}
