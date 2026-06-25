package com.parkinglot.controller;

import com.parkinglot.dto.AvailabilityResponse;
import com.parkinglot.dto.EntryRequest;
import com.parkinglot.dto.ExitReceiptResponse;
import com.parkinglot.dto.ExitRequest;
import com.parkinglot.dto.TicketResponse;
import com.parkinglot.service.ParkingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for the parking lot.
 *
 * <pre>
 *   POST /api/v1/parking/entry            check a vehicle in (allocate + issue ticket)
 *   POST /api/v1/parking/exit             check a vehicle out (fee + free spot)
 *   GET  /api/v1/parking/tickets/{number} look up a ticket
 *   GET  /api/v1/parking/availability     real-time availability snapshot
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/parking")
public class ParkingController {

    private final ParkingService parkingService;

    public ParkingController(ParkingService parkingService) {
        this.parkingService = parkingService;
    }

    @PostMapping("/entry")
    public ResponseEntity<TicketResponse> enter(@Valid @RequestBody EntryRequest request) {
        TicketResponse ticket = parkingService.checkIn(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ticket);
    }

    @PostMapping("/exit")
    public ResponseEntity<ExitReceiptResponse> exit(@Valid @RequestBody ExitRequest request) {
        return ResponseEntity.ok(parkingService.checkOut(request));
    }

    @GetMapping("/tickets/{ticketNumber}")
    public ResponseEntity<TicketResponse> getTicket(@PathVariable String ticketNumber) {
        return ResponseEntity.ok(parkingService.getTicket(ticketNumber));
    }

    @GetMapping("/availability")
    public ResponseEntity<AvailabilityResponse> availability() {
        return ResponseEntity.ok(parkingService.getAvailability());
    }
}
