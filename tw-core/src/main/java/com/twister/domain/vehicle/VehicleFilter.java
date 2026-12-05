package com.twister.domain.vehicle;

/** Search criteria for vehicles; {@code null} fields do not filter. */
public record VehicleFilter(
        String name, String model, Long brandId, Long vehicleTypeId, Integer issueYear, Long countryId) {}
