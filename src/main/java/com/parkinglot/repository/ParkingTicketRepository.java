package com.parkinglot.repository;

import com.parkinglot.model.ParkingTicket;
import com.parkinglot.model.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ParkingTicketRepository extends JpaRepository<ParkingTicket, Long> {

    Optional<ParkingTicket> findByTicketNumber(String ticketNumber);

    /**
     * Used to reject a second entry for a vehicle that is already parked.
     */
    boolean existsByVehicle_LicensePlateAndStatus(String licensePlate, TicketStatus status);
}
