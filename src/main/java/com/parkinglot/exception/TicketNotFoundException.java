package com.parkinglot.exception;

/**
 * Thrown when a ticket number does not match any ticket.
 */
public class TicketNotFoundException extends RuntimeException {

    public TicketNotFoundException(String ticketNumber) {
        super("No ticket found with number " + ticketNumber);
    }
}
