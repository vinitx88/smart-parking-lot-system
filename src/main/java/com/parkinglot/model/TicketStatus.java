package com.parkinglot.model;

/**
 * State of a parking ticket. A ticket is ACTIVE while the vehicle is parked and
 * becomes PAID once the vehicle has checked out and the fee has been settled.
 */
public enum TicketStatus {
    ACTIVE,
    PAID
}
