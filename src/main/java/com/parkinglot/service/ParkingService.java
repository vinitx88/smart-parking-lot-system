package com.parkinglot.service;

import com.parkinglot.dto.AvailabilityResponse;
import com.parkinglot.dto.EntryRequest;
import com.parkinglot.dto.ExitReceiptResponse;
import com.parkinglot.dto.ExitRequest;
import com.parkinglot.dto.TicketResponse;
import com.parkinglot.exception.ParkingLotFullException;
import com.parkinglot.exception.TicketAlreadyClosedException;
import com.parkinglot.exception.TicketNotFoundException;
import com.parkinglot.exception.VehicleAlreadyParkedException;
import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.ParkingTicket;
import com.parkinglot.model.SpotStatus;
import com.parkinglot.model.SpotType;
import com.parkinglot.model.TicketStatus;
import com.parkinglot.model.Vehicle;
import com.parkinglot.repository.ParkingSpotRepository;
import com.parkinglot.repository.ParkingTicketRepository;
import com.parkinglot.repository.VehicleRepository;
import com.parkinglot.service.allocation.SpotAllocationStrategy;
import com.parkinglot.service.fee.FeeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates the parking lifecycle: check-in (allocate + issue ticket), check-out
 * (compute fee + release spot), ticket lookup, and the real-time availability view.
 *
 * <p>Each mutating operation runs in its own transaction. Spot allocation itself is
 * made concurrency-safe by the atomic claim in {@link SpotAllocationStrategy}; wrapping
 * the whole check-in in a transaction means a failure after claiming (e.g. ticket save
 * error) rolls the claim back, so a spot is never leaked.
 */
@Service
public class ParkingService {

    private static final Logger log = LoggerFactory.getLogger(ParkingService.class);

    private final ParkingSpotRepository spotRepository;
    private final VehicleRepository vehicleRepository;
    private final ParkingTicketRepository ticketRepository;
    private final SpotAllocationStrategy allocationStrategy;
    private final FeeService feeService;
    private final Clock clock;

    public ParkingService(ParkingSpotRepository spotRepository,
                          VehicleRepository vehicleRepository,
                          ParkingTicketRepository ticketRepository,
                          SpotAllocationStrategy allocationStrategy,
                          FeeService feeService,
                          Clock clock) {
        this.spotRepository = spotRepository;
        this.vehicleRepository = vehicleRepository;
        this.ticketRepository = ticketRepository;
        this.allocationStrategy = allocationStrategy;
        this.feeService = feeService;
        this.clock = clock;
    }

    /**
     * Check a vehicle in: allocate the best-fit available spot and issue a ticket.
     *
     * @throws VehicleAlreadyParkedException if the plate already has an active ticket
     * @throws ParkingLotFullException       if no compatible spot is free
     */
    @Transactional
    public TicketResponse checkIn(EntryRequest request) {
        String plate = request.licensePlate().trim().toUpperCase();

        if (ticketRepository.existsByVehicle_LicensePlateAndStatus(plate, TicketStatus.ACTIVE)) {
            throw new VehicleAlreadyParkedException(plate);
        }

        // Claim the spot first. The atomic claim flushes and clears the persistence
        // context, so we resolve the vehicle afterward to keep it managed for the save.
        ParkingSpot spot = allocationStrategy.allocate(request.vehicleType())
                .orElseThrow(() -> new ParkingLotFullException(request.vehicleType()));

        Vehicle vehicle = findOrCreateVehicle(plate, request.vehicleType());

        ParkingTicket ticket = new ParkingTicket(generateTicketNumber(), vehicle, spot, Instant.now(clock));
        ticketRepository.save(ticket);

        log.info("Checked in {} ({}) -> spot {} on floor {} [ticket {}]",
                plate, vehicle.getVehicleType(), spot.getSpotNumber(),
                spot.getFloor().getFloorNumber(), ticket.getTicketNumber());

        return TicketResponse.from(ticket);
    }

    /**
     * Check a vehicle out: stamp the exit time, compute the fee, and free the spot.
     *
     * @throws TicketNotFoundException      if the ticket number is unknown
     * @throws TicketAlreadyClosedException if the ticket was already paid
     */
    @Transactional
    public ExitReceiptResponse checkOut(ExitRequest request) {
        ParkingTicket ticket = ticketRepository.findByTicketNumber(request.ticketNumber())
                .orElseThrow(() -> new TicketNotFoundException(request.ticketNumber()));

        if (!ticket.isActive()) {
            throw new TicketAlreadyClosedException(request.ticketNumber());
        }

        Instant exitTime = Instant.now(clock);
        BigDecimal fee = feeService.calculateFee(
                ticket.getVehicle().getVehicleType(), ticket.getEntryTime(), exitTime);

        ticket.close(exitTime, fee);
        ticket.getSpot().free();   // managed entity; flushed at commit (optimistic-locked)

        log.info("Checked out ticket {}: spot {} freed, fee {}",
                ticket.getTicketNumber(), ticket.getSpot().getSpotNumber(), fee);

        return ExitReceiptResponse.from(ticket);
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicket(String ticketNumber) {
        return ticketRepository.findByTicketNumber(ticketNumber)
                .map(TicketResponse::from)
                .orElseThrow(() -> new TicketNotFoundException(ticketNumber));
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse getAvailability() {
        long total = spotRepository.count();
        long available = spotRepository.countByStatus(SpotStatus.AVAILABLE);
        long occupied = spotRepository.countByStatus(SpotStatus.OCCUPIED);

        Map<SpotType, AvailabilityResponse.TypeAvailability> byType = new EnumMap<>(SpotType.class);
        for (SpotType type : SpotType.values()) {
            long typeAvailable = spotRepository.countBySpotTypeAndStatus(type, SpotStatus.AVAILABLE);
            long typeOccupied = spotRepository.countBySpotTypeAndStatus(type, SpotStatus.OCCUPIED);
            byType.put(type, new AvailabilityResponse.TypeAvailability(
                    typeAvailable, typeOccupied, typeAvailable + typeOccupied));
        }

        return new AvailabilityResponse(total, available, occupied, byType);
    }

    /**
     * Look up the vehicle by plate, creating it on first sighting. The {@code vehicle}
     * table's unique constraint on {@code license_plate} is the source of truth: a
     * single physical vehicle cannot present at two gates at once, so the realistic
     * path is find-or-insert. (Were a genuine duplicate insert ever to race, the
     * constraint rejects it rather than allowing two rows.)
     */
    private Vehicle findOrCreateVehicle(String plate, com.parkinglot.model.VehicleType type) {
        return vehicleRepository.findByLicensePlate(plate)
                .orElseGet(() -> vehicleRepository.save(new Vehicle(plate, type)));
    }

    private String generateTicketNumber() {
        return "TKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
