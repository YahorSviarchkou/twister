package com.twister.desktop.shared;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;

/**
 * Opens the intake of a new order over the current screen, which back returns to. Screens that offer "new order" (the
 * orders table, the customer card) go through it, so they do not know the intake screen, which itself opens orders and
 * customers. The intake declares one bean of this type; without it the screens hide their buttons.
 */
public interface IntakeStarter {

    /** Shows an empty intake. */
    void start();

    /**
     * Shows the intake with this customer picked.
     *
     * @param vehicle the vehicle to pick as well, {@code null} to let the front desk choose or add one
     */
    void startFor(CustomerId customer, VehicleId vehicle);
}
