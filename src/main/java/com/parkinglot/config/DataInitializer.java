package com.parkinglot.config;

import com.parkinglot.model.Floor;
import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.SpotType;
import com.parkinglot.repository.FloorRepository;
import com.parkinglot.repository.ParkingSpotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Seeds a sample multi-floor lot on startup so the API is usable immediately.
 * Runs only when the lot is empty, so it is safe across restarts. Excluded from the
 * test profile (tests build their own fixtures).
 */
@Component
@Profile("!test")
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    // Per-floor layout: how many spots of each size.
    private static final int FLOORS = 3;
    private static final int MOTORCYCLE_SPOTS_PER_FLOOR = 5;
    private static final int COMPACT_SPOTS_PER_FLOOR = 10;
    private static final int LARGE_SPOTS_PER_FLOOR = 3;

    private final FloorRepository floorRepository;
    private final ParkingSpotRepository spotRepository;

    public DataInitializer(FloorRepository floorRepository, ParkingSpotRepository spotRepository) {
        this.floorRepository = floorRepository;
        this.spotRepository = spotRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (spotRepository.count() > 0) {
            log.info("Parking lot already initialized ({} spots); skipping seed.", spotRepository.count());
            return;
        }

        List<ParkingSpot> spots = new ArrayList<>();
        for (int floorNumber = 1; floorNumber <= FLOORS; floorNumber++) {
            Floor floor = floorRepository.save(new Floor(floorNumber, "Level " + floorNumber));
            addSpots(spots, floor, SpotType.MOTORCYCLE, MOTORCYCLE_SPOTS_PER_FLOOR);
            addSpots(spots, floor, SpotType.COMPACT, COMPACT_SPOTS_PER_FLOOR);
            addSpots(spots, floor, SpotType.LARGE, LARGE_SPOTS_PER_FLOOR);
        }
        spotRepository.saveAll(spots);

        log.info("Seeded {} floors with {} parking spots total.", FLOORS, spots.size());
    }

    private void addSpots(List<ParkingSpot> sink, Floor floor, SpotType type, int count) {
        String prefix = switch (type) {
            case MOTORCYCLE -> "M";
            case COMPACT -> "C";
            case LARGE -> "L";
        };
        for (int i = 1; i <= count; i++) {
            // e.g. F1-C03 : floor 1, compact spot 3
            String spotNumber = String.format("F%d-%s%02d", floor.getFloorNumber(), prefix, i);
            sink.add(new ParkingSpot(spotNumber, type, floor));
        }
    }
}
