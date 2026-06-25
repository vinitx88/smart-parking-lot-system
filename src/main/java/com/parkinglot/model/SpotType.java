package com.parkinglot.model;

/**
 * Physical size class of a parking spot. Ordered smallest to largest so that a
 * "best-fit" allocation can prefer the smallest spot a vehicle fits into,
 * preserving larger spots for larger vehicles.
 */
public enum SpotType {
    MOTORCYCLE,
    COMPACT,   // standard car spot
    LARGE      // bus / oversized
}
