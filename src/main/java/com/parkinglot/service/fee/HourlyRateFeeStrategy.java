package com.parkinglot.service.fee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/**
 * "Base fee plus per-started-hour" pricing — the most common parking tariff.
 *
 * <p>{@code fee = baseFee + ceil(minutes / 60) * hourlyRate}. Any partial hour is
 * rounded up (15 minutes over still bills a full hour), which matches how real lots
 * charge. A zero (or negative) billable duration costs nothing.
 */
public class HourlyRateFeeStrategy implements FeeCalculationStrategy {

    private static final int MINUTES_PER_HOUR = 60;

    private final BigDecimal baseFee;
    private final BigDecimal hourlyRate;

    public HourlyRateFeeStrategy(BigDecimal baseFee, BigDecimal hourlyRate) {
        this.baseFee = baseFee;
        this.hourlyRate = hourlyRate;
    }

    @Override
    public BigDecimal calculate(Duration billableDuration) {
        if (billableDuration == null || billableDuration.isZero() || billableDuration.isNegative()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        long minutes = billableDuration.toMinutes();
        // Round up to the next started hour.
        long startedHours = (minutes + MINUTES_PER_HOUR - 1) / MINUTES_PER_HOUR;

        return baseFee
                .add(hourlyRate.multiply(BigDecimal.valueOf(startedHours)))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
