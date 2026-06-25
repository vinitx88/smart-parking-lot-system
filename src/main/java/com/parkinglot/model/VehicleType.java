package com.parkinglot.model;

import java.util.List;

/**
 * Category of vehicle the lot accepts.
 *
 * <p>Each type declares the spot sizes it can occupy, in <em>preference order</em>
 * (smallest acceptable spot first). This list drives the best-fit allocation
 * algorithm: a motorcycle is parked in a motorcycle spot when available, and only
 * spills into larger spots when its preferred size is full.
 */
public enum VehicleType {

    MOTORCYCLE(List.of(SpotType.MOTORCYCLE, SpotType.COMPACT, SpotType.LARGE)),
    CAR(List.of(SpotType.COMPACT, SpotType.LARGE)),
    BUS(List.of(SpotType.LARGE));

    private final List<SpotType> compatibleSpotTypes;

    VehicleType(List<SpotType> compatibleSpotTypes) {
        this.compatibleSpotTypes = compatibleSpotTypes;
    }

    /**
     * Spot sizes this vehicle can use, ordered from most to least preferred.
     */
    public List<SpotType> compatibleSpotTypes() {
        return compatibleSpotTypes;
    }
}
