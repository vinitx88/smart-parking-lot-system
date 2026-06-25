package com.parkinglot.dto;

import com.parkinglot.model.ParkingTicket;
import com.parkinglot.model.TicketStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Receipt returned on check-out: timing breakdown plus the computed fee.
 */
public record ExitReceiptResponse(
        String ticketNumber,
        String licensePlate,
        String spotNumber,
        Instant entryTime,
        Instant exitTime,
        long durationMinutes,
        BigDecimal fee,
        TicketStatus status
) {

    public static ExitReceiptResponse from(ParkingTicket ticket) {
        long minutes = Duration.between(ticket.getEntryTime(), ticket.getExitTime()).toMinutes();
        return new ExitReceiptResponse(
                ticket.getTicketNumber(),
                ticket.getVehicle().getLicensePlate(),
                ticket.getSpot().getSpotNumber(),
                ticket.getEntryTime(),
                ticket.getExitTime(),
                minutes,
                ticket.getFee(),
                ticket.getStatus()
        );
    }
}
