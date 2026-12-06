package com.twister.desktop.shared;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import java.util.ArrayList;
import java.util.List;

/** Notes the intakes a screen starts: {@code "new"} for an empty one, {@code "<customer> <vehicle>"} otherwise. */
public class RecordingIntakeStarter implements IntakeStarter {

    public final List<String> started = new ArrayList<>();

    @Override
    public void start() {
        started.add("new");
    }

    @Override
    public void startFor(CustomerId customer, VehicleId vehicle) {
        started.add(customer + " " + vehicle);
    }
}
