package com.parkinglot.service.allocation;

import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.VehicleType;

import java.util.Optional;

/**
 * Strategy for choosing and reserving a spot for an incoming vehicle.
 *
 * <p>Implementations are responsible for atomically <em>claiming</em> the spot they
 * return (marking it OCCUPIED) so the result is safe to hand to a single caller under
 * concurrency. Swapping the allocation policy (best-fit, nearest-to-elevator,
 * load-balanced across floors, …) is a matter of providing a different bean.
 */
public interface SpotAllocationStrategy {

    /**
     * Find and reserve a spot for the given vehicle type.
     *
     * @return the claimed spot, or empty if the lot has no compatible free spot.
     */
    Optional<ParkingSpot> allocate(VehicleType vehicleType);
}
