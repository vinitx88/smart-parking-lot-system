package com.parkinglot.service.fee;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Strategy for turning a parked duration into a charge. One implementation is bound
 * per {@link com.parkinglot.model.VehicleType}, so pricing rules can differ by
 * vehicle (and new schemes — flat daily cap, weekend rate, EV discount — can be added
 * as new implementations without touching callers).
 */
public interface FeeCalculationStrategy {

    /**
     * @param billableDuration time the vehicle was parked, after any grace period has
     *                         already been deducted (never negative)
     * @return the fee, with a money scale of 2
     */
    BigDecimal calculate(Duration billableDuration);
}
