package com.parkinglot.service.allocation;

import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.SpotType;
import com.parkinglot.model.VehicleType;
import com.parkinglot.repository.ParkingSpotRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Default allocation policy: <strong>best-fit, lowest-floor-first</strong>.
 *
 * <p>For the incoming vehicle we walk its compatible spot sizes from smallest to
 * largest (e.g. a car tries COMPACT before spilling into LARGE). Within a size we
 * prefer the lowest floor and lowest spot number. This keeps big spots free for big
 * vehicles and clusters cars near the entrance.
 *
 * <p><strong>Concurrency:</strong> we read a small batch of candidate ids, then try
 * to claim them one at a time via the repository's atomic compare-and-set update. If
 * a racing thread grabbed our first candidate, the claim returns 0 and we try the
 * next — so no two vehicles can ever be handed the same spot, without taking any
 * coarse-grained lock.
 */
@Component
public class BestFitAllocationStrategy implements SpotAllocationStrategy {

    /** How many candidate spots to pull per size before retrying the query. */
    private static final int CANDIDATE_BATCH_SIZE = 16;

    private final ParkingSpotRepository spotRepository;

    public BestFitAllocationStrategy(ParkingSpotRepository spotRepository) {
        this.spotRepository = spotRepository;
    }

    @Override
    public Optional<ParkingSpot> allocate(VehicleType vehicleType) {
        for (SpotType spotType : vehicleType.compatibleSpotTypes()) {
            Optional<ParkingSpot> claimed = claimFirstAvailable(spotType);
            if (claimed.isPresent()) {
                return claimed;
            }
        }
        return Optional.empty();
    }

    private Optional<ParkingSpot> claimFirstAvailable(SpotType spotType) {
        List<Long> candidates = spotRepository.findAvailableSpotIds(
                spotType, PageRequest.of(0, CANDIDATE_BATCH_SIZE));

        for (Long spotId : candidates) {
            // Atomic CAS: only one concurrent caller wins this row.
            if (spotRepository.claimSpot(spotId) == 1) {
                // Re-load the now-managed, freshly-claimed entity for the caller.
                return spotRepository.findById(spotId);
            }
        }
        return Optional.empty();
    }
}
