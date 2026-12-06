package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleId;

/** Staff open the service book of a vehicle: every repair it had in the workshop, with the work and the parts. */
public record ShowServiceBook(VehicleId vehicle) {}
