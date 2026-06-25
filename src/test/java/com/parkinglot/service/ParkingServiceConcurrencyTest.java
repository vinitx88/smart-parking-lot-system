package com.parkinglot.service;

import com.parkinglot.dto.EntryRequest;
import com.parkinglot.dto.TicketResponse;
import com.parkinglot.exception.ParkingLotFullException;
import com.parkinglot.model.Floor;
import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.SpotStatus;
import com.parkinglot.model.SpotType;
import com.parkinglot.model.VehicleType;
import com.parkinglot.repository.FloorRepository;
import com.parkinglot.repository.ParkingSpotRepository;
import com.parkinglot.repository.ParkingTicketRepository;
import com.parkinglot.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The critical concurrency guarantee: when far more vehicles arrive at once than there
 * are spots, the system must hand out each spot to <em>exactly one</em> vehicle — never
 * double-book and never over-fill the lot.
 */
@SpringBootTest
@ActiveProfiles("test")
class ParkingServiceConcurrencyTest {

    private static final int CAPACITY = 10;
    private static final int CONCURRENT_VEHICLES = 30;

    @Autowired private ParkingService parkingService;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ParkingSpotRepository spotRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private ParkingTicketRepository ticketRepository;

    @BeforeEach
    void seedLot() {
        // Start from a clean lot with exactly CAPACITY compact spots.
        ticketRepository.deleteAll();
        vehicleRepository.deleteAll();
        spotRepository.deleteAll();
        floorRepository.deleteAll();

        Floor floor = floorRepository.save(new Floor(1, "Level 1"));
        List<ParkingSpot> spots = new ArrayList<>();
        for (int i = 1; i <= CAPACITY; i++) {
            spots.add(new ParkingSpot(String.format("F1-C%02d", i), SpotType.COMPACT, floor));
        }
        spotRepository.saveAll(spots);
    }

    @Test
    void concurrentEntriesNeverDoubleBookOrOverfill() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_VEHICLES);
        CountDownLatch startGun = new CountDownLatch(1);

        List<Future<TicketResponse>> futures = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_VEHICLES; i++) {
            String plate = "CAR-" + i;
            futures.add(pool.submit(() -> {
                startGun.await();   // release all threads at the same instant
                return parkingService.checkIn(new EntryRequest(plate, VehicleType.CAR));
            }));
        }

        startGun.countDown();

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger lotFull = new AtomicInteger();
        List<String> assignedSpots = new ArrayList<>();

        for (Future<TicketResponse> future : futures) {
            try {
                TicketResponse ticket = future.get();
                succeeded.incrementAndGet();
                synchronized (assignedSpots) {
                    assignedSpots.add(ticket.spotNumber());
                }
            } catch (Exception e) {
                // ExecutionException wraps the real cause thrown inside the worker.
                if (e.getCause() instanceof ParkingLotFullException) {
                    lotFull.incrementAndGet();
                } else {
                    throw e; // any other exception is a real failure
                }
            }
        }
        pool.shutdown();

        // Exactly CAPACITY vehicles parked; the rest were correctly turned away.
        assertThat(succeeded.get()).isEqualTo(CAPACITY);
        assertThat(lotFull.get()).isEqualTo(CONCURRENT_VEHICLES - CAPACITY);

        // No spot was handed to two vehicles.
        assertThat(assignedSpots).doesNotHaveDuplicates();
        assertThat(assignedSpots).hasSize(CAPACITY);

        // The lot's own view agrees: every spot is occupied, none free.
        assertThat(spotRepository.countByStatus(SpotStatus.OCCUPIED)).isEqualTo(CAPACITY);
        assertThat(spotRepository.countByStatus(SpotStatus.AVAILABLE)).isZero();
    }
}
