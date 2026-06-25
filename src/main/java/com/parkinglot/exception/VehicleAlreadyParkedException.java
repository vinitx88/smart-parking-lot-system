package com.parkinglot.exception;

/**
 * Thrown when a vehicle that already has an active ticket tries to enter again.
 */
public class VehicleAlreadyParkedException extends RuntimeException {

    public VehicleAlreadyParkedException(String licensePlate) {
        super("Vehicle " + licensePlate + " is already parked and has an active ticket.");
    }
}
