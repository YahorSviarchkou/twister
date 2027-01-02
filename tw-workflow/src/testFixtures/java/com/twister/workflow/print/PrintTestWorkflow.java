package com.twister.workflow.print;

import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.workshop.WorkshopTestWorkflow;

/**
 * The printed documents wired by hand over in-memory ports: customers, vehicles and orders from
 * {@link CustomerCardTestWorkflow}, the workshop from {@link WorkshopTestWorkflow}, one session for all of them.
 */
public class PrintTestWorkflow {

    public final CustomerCardTestWorkflow intake = new CustomerCardTestWorkflow();
    public final WorkshopTestWorkflow workshop = new WorkshopTestWorkflow(intake.orders.session);
    public final ShowIntakeDocumentsHandler documents = new ShowIntakeDocumentsHandler(
            intake.orders.queries,
            intake.vehicles,
            workshop.settings,
            intake.orders.session,
            intake.orders.access,
            intake.orders.clock);
    public final ShowWorkReceiptHandler workReceipt = new ShowWorkReceiptHandler(
            intake.orders.queries,
            intake.vehicles,
            workshop.settings,
            intake.orders.session,
            intake.orders.access,
            intake.orders.clock);
}
