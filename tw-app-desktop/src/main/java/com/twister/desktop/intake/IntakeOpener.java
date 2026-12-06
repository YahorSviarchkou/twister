package com.twister.desktop.intake;

import com.twister.desktop.shared.IntakeStarter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.View;
import org.springframework.stereotype.Component;

/** Opens a new intake over the current screen, which back returns to. */
@Component
class IntakeOpener implements IntakeStarter {

    private final Navigator navigator;

    IntakeOpener(Navigator navigator) {
        this.navigator = navigator;
    }

    @Override
    public void start() {
        navigator.open(IntakeView.class);
    }

    @Override
    public void startFor(CustomerId customer, VehicleId vehicle) {
        navigator.open(IntakeView.class, intake -> intake.startFor(customer, vehicle));
    }

    /**
     * What Ctrl+N does: an intake over the current screen, or if the intake is already shown, the next one only after
     * an accepted order, so an intake being filled in is never lost.
     */
    void startFromShortcut() {
        View<?> current = navigator.currentProperty().get();
        if (current != null && current.controller() instanceof IntakeView intake) {
            intake.startAnother();
        } else {
            start();
        }
    }
}
