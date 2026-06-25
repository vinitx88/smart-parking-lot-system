package com.parkinglot.dto;

import com.parkinglot.model.SpotType;

import java.util.Map;

/**
 * Real-time availability snapshot for the whole lot.
 */
public record AvailabilityResponse(
        long totalSpots,
        long availableSpots,
        long occupiedSpots,
        Map<SpotType, TypeAvailability> byType
) {

    public record TypeAvailability(long available, long occupied, long total) {
    }
}
