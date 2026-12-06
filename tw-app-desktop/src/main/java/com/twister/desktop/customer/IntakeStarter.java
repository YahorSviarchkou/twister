package com.twister.desktop.customer;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;

/**
 * Opens the intake for a known customer: the customers screen offers "new order for this customer" through it, so it
 * does not know the intake screen. The intake declares one bean of this type; without it the screen hides the button.
 */
// TODO(tw-53): open the intake prefilled: implement this as a bean of the intake package, for example with
//  navigator.open(IntakeView.class, intake -> intake.startFor(customer, vehicle)).
public interface IntakeStarter {

    /**
     * Shows the intake with this customer picked.
     *
     * @param vehicle the vehicle to pick as well, {@code null} to let the front desk choose or add one
     */
    void startFor(CustomerId customer, VehicleId vehicle);
}
