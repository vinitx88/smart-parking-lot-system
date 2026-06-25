package com.parkinglot.service.fee;

import com.parkinglot.config.TariffProperties;
import com.parkinglot.model.VehicleType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for fee selection-by-type and the grace-period rule. Builds the tariff
 * config by hand so it needs no Spring context.
 */
class FeeServiceTest {

    private static final Instant ENTRY = Instant.parse("2026-06-25T10:00:00Z");

    private final FeeService feeService = new FeeService(tariff());

    private static TariffProperties tariff() {
        TariffProperties props = new TariffProperties();
        props.setGracePeriodMinutes(15);
        props.setTariff(Map.of(
                "motorcycle", rate("10", "5"),
                "car", rate("20", "15"),
                "bus", rate("50", "40")
        ));
        return props;
    }

    private static TariffProperties.Rate rate(String base, String hourly) {
        TariffProperties.Rate r = new TariffProperties.Rate();
        r.setBaseFee(new BigDecimal(base));
        r.setHourlyRate(new BigDecimal(hourly));
        return r;
    }

    private BigDecimal feeFor(VehicleType type, long minutes) {
        return feeService.calculateFee(type, ENTRY, ENTRY.plus(Duration.ofMinutes(minutes)));
    }

    @Test
    void withinGracePeriodIsFree() {
        assertThat(feeFor(VehicleType.CAR, 10)).isEqualByComparingTo("0.00");
        assertThat(feeFor(VehicleType.CAR, 15)).isEqualByComparingTo("0.00"); // boundary inclusive
    }

    @Test
    void justPastGraceChargesFullFirstHour() {
        // 16 min -> past grace -> 1 started hour for a car -> 20 + 15
        assertThat(feeFor(VehicleType.CAR, 16)).isEqualByComparingTo("35.00");
    }

    @Test
    void feeDiffersByVehicleType() {
        // 90 minutes -> 2 started hours
        assertThat(feeFor(VehicleType.MOTORCYCLE, 90)).isEqualByComparingTo("20.00"); // 10 + 2*5
        assertThat(feeFor(VehicleType.CAR, 90)).isEqualByComparingTo("50.00");        // 20 + 2*15
        assertThat(feeFor(VehicleType.BUS, 90)).isEqualByComparingTo("130.00");       // 50 + 2*40
    }

    @Test
    void exitBeforeEntryIsTreatedAsZero() {
        assertThat(feeService.calculateFee(VehicleType.CAR, ENTRY, ENTRY.minusSeconds(60)))
                .isEqualByComparingTo("0.00");
    }
}
