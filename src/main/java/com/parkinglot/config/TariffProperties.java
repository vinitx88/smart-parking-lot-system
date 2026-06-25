package com.parkinglot.config;

import com.parkinglot.model.VehicleType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Externalized pricing, bound from the {@code parkinglot.*} keys in application.yml.
 * Keeping rates in configuration means re-pricing the lot is a config change, not a
 * code change.
 */
@ConfigurationProperties(prefix = "parkinglot")
public class TariffProperties {

    /** Display name of the lot. */
    private String name = "Parking Lot";

    /** Minutes a vehicle may stay free before any charge applies. */
    private int gracePeriodMinutes = 0;

    /** Per-vehicle-type rate card. */
    private Map<String, Rate> tariff = new java.util.HashMap<>();

    public static class Rate {
        /** Flat fee applied once per session (e.g. entry fee). */
        private BigDecimal baseFee = BigDecimal.ZERO;
        /** Charge per started hour beyond the grace period. */
        private BigDecimal hourlyRate = BigDecimal.ZERO;

        public BigDecimal getBaseFee() {
            return baseFee;
        }

        public void setBaseFee(BigDecimal baseFee) {
            this.baseFee = baseFee;
        }

        public BigDecimal getHourlyRate() {
            return hourlyRate;
        }

        public void setHourlyRate(BigDecimal hourlyRate) {
            this.hourlyRate = hourlyRate;
        }
    }

    /**
     * Resolve the rate card for a vehicle type, normalizing case so {@code car} in
     * yaml maps to {@link VehicleType#CAR}.
     */
    public Rate rateFor(VehicleType type) {
        Rate rate = tariff.get(type.name().toLowerCase());
        if (rate == null) {
            throw new IllegalStateException("No tariff configured for vehicle type " + type);
        }
        return rate;
    }

    /** Convenience view keyed by the enum, used during startup validation. */
    public Map<VehicleType, Rate> ratesByType() {
        Map<VehicleType, Rate> result = new EnumMap<>(VehicleType.class);
        for (VehicleType type : VehicleType.values()) {
            Rate rate = tariff.get(type.name().toLowerCase());
            if (rate != null) {
                result.put(type, rate);
            }
        }
        return result;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getGracePeriodMinutes() {
        return gracePeriodMinutes;
    }

    public void setGracePeriodMinutes(int gracePeriodMinutes) {
        this.gracePeriodMinutes = gracePeriodMinutes;
    }

    public Map<String, Rate> getTariff() {
        return tariff;
    }

    public void setTariff(Map<String, Rate> tariff) {
        this.tariff = tariff;
    }
}
