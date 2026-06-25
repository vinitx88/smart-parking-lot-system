package com.parkinglot.dto;

import com.parkinglot.model.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Check-in request: the vehicle presenting at the entry barrier.
 */
public record EntryRequest(

        @NotBlank(message = "licensePlate is required")
        String licensePlate,

        @NotNull(message = "vehicleType is required (MOTORCYCLE, CAR or BUS)")
        VehicleType vehicleType
) {
}
