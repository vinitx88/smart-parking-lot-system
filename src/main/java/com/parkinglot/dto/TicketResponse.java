package com.parkinglot.dto;

import com.parkinglot.model.ParkingTicket;
import com.parkinglot.model.SpotType;
import com.parkinglot.model.TicketStatus;
import com.parkinglot.model.VehicleType;

import java.time.Instant;

/**
 * Ticket issued on check-in (also returned when looking a ticket up).
 */
public record TicketResponse(
        String ticketNumber,
        String licensePlate,
        VehicleType vehicleType,
        String spotNumber,
        SpotType spotType,
        int floorNumber,
        Instant entryTime,
        TicketStatus status
) {

    public static TicketResponse from(ParkingTicket ticket) {
        return new TicketResponse(
                ticket.getTicketNumber(),
                ticket.getVehicle().getLicensePlate(),
                ticket.getVehicle().getVehicleType(),
                ticket.getSpot().getSpotNumber(),
                ticket.getSpot().getSpotType(),
                ticket.getSpot().getFloor().getFloorNumber(),
                ticket.getEntryTime(),
                ticket.getStatus()
        );
    }
}
