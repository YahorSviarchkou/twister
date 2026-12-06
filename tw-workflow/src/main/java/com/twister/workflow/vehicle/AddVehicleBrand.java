package com.twister.workflow.vehicle;

/**
 * The front desk adds a vehicle brand while registering a vehicle.
 *
 * @param name required and unique, ignoring case
 */
public record AddVehicleBrand(String name) {}
