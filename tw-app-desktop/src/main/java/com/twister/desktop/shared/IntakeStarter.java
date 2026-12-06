package com.twister.desktop.shared;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;

/**
 * Opens the intake of a new order over the current screen, which back returns to. What offers "new order" (the top bar
 * of the shell, the customer card) goes through it, so it does not know the intake screen, which itself opens orders
 * and customers. The intake declares one bean of this type; without it the buttons are hidden.
 */
public interface IntakeStarter {

    /**
     * Shows an empty intake. On the intake itself it starts the next one only after an accepted order, so an intake
     * being filled in is kept.
     */
    void start();

    /**
     * Shows the intake with this customer picked.
     *
     * @param vehicle the vehicle to pick as well, {@code null} to let the front desk choose or add one
     */
    void startFor(CustomerId customer, VehicleId vehicle);
}
