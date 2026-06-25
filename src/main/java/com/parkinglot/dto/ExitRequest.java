package com.parkinglot.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Check-out request: identified by the ticket issued at entry.
 */
public record ExitRequest(

        @NotBlank(message = "ticketNumber is required")
        String ticketNumber
) {
}
