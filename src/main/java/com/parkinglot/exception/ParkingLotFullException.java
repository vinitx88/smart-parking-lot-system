package com.parkinglot.exception;

import com.parkinglot.model.VehicleType;

/**
 * Thrown when no compatible spot is free for an incoming vehicle.
 */
public class ParkingLotFullException extends RuntimeException {

    public ParkingLotFullException(VehicleType vehicleType) {
        super("No available spot for vehicle type " + vehicleType + "; the lot is full.");
    }
}
