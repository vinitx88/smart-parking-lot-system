package com.parkinglot.exception;

/**
 * Thrown when attempting to check out a ticket that has already been paid/closed.
 */
public class TicketAlreadyClosedException extends RuntimeException {

    public TicketAlreadyClosedException(String ticketNumber) {
        super("Ticket " + ticketNumber + " has already been closed.");
    }
}
