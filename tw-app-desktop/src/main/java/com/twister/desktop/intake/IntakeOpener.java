package com.twister.desktop.intake;

import com.twister.desktop.customer.IntakeStarter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.navigation.Navigator;
import org.springframework.stereotype.Component;

/** Opens a new intake over the current screen, which back returns to. */
@Component
class IntakeOpener implements IntakeStarter {

    private final Navigator navigator;

    IntakeOpener(Navigator navigator) {
        this.navigator = navigator;
    }

    @Override
    public void startFor(CustomerId customer, VehicleId vehicle) {
        navigator.open(IntakeView.class, intake -> intake.startFor(customer, vehicle));
    }
}
