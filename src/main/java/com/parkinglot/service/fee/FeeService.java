package com.parkinglot.service.fee;

import com.parkinglot.config.TariffProperties;
import com.parkinglot.model.VehicleType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/**
 * Computes parking fees. Owns the global grace period and dispatches the actual rate
 * math to a per-vehicle-type {@link FeeCalculationStrategy} built from configuration.
 */
@Service
public class FeeService {

    private final int gracePeriodMinutes;
    private final Map<VehicleType, FeeCalculationStrategy> strategies = new EnumMap<>(VehicleType.class);

    public FeeService(TariffProperties tariff) {
        this.gracePeriodMinutes = tariff.getGracePeriodMinutes();
        // Assemble one pricing strategy per vehicle type from the rate card.
        tariff.ratesByType().forEach((type, rate) ->
                strategies.put(type, new HourlyRateFeeStrategy(rate.getBaseFee(), rate.getHourlyRate())));
    }

    /**
     * Calculate the fee for a session.
     *
     * @param vehicleType type of the parked vehicle (selects the rate card)
     * @param entryTime   check-in time
     * @param exitTime    check-out time
     * @return the charge (money scale 2); zero if the stay is within the grace period
     */
    public BigDecimal calculateFee(VehicleType vehicleType, Instant entryTime, Instant exitTime) {
        Duration stay = Duration.between(entryTime, exitTime);
        if (stay.isNegative()) {
            stay = Duration.ZERO;
        }

        if (stay.toMinutes() <= gracePeriodMinutes) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // Bill from entry (grace is a threshold, not a free deduction): once a vehicle
        // is past the grace window, the whole stay is chargeable.
        FeeCalculationStrategy strategy = strategies.get(vehicleType);
        if (strategy == null) {
            throw new IllegalStateException("No fee strategy configured for " + vehicleType);
        }
        return strategy.calculate(stay);
    }
}
