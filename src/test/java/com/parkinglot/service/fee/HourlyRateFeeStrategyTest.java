package com.parkinglot.service.fee;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the "base + per-started-hour" pricing math.
 */
class HourlyRateFeeStrategyTest {

    private final HourlyRateFeeStrategy strategy =
            new HourlyRateFeeStrategy(new BigDecimal("20"), new BigDecimal("15"));

    @Test
    void zeroDurationCostsNothing() {
        assertThat(strategy.calculate(Duration.ZERO)).isEqualByComparingTo("0.00");
    }

    @Test
    void negativeDurationCostsNothing() {
        assertThat(strategy.calculate(Duration.ofMinutes(-5))).isEqualByComparingTo("0.00");
    }

    @Test
    void partialHourRoundsUpToOne() {
        // 30 minutes -> 1 started hour -> 20 + 1*15
        assertThat(strategy.calculate(Duration.ofMinutes(30))).isEqualByComparingTo("35.00");
    }

    @Test
    void exactlyOneHourBillsOneHour() {
        assertThat(strategy.calculate(Duration.ofMinutes(60))).isEqualByComparingTo("35.00");
    }

    @Test
    void oneHourPlusOneMinuteBillsTwoHours() {
        // 61 minutes -> 2 started hours -> 20 + 2*15
        assertThat(strategy.calculate(Duration.ofMinutes(61))).isEqualByComparingTo("50.00");
    }

    @Test
    void multiHourStay() {
        // 3h20m -> 4 started hours -> 20 + 4*15
        assertThat(strategy.calculate(Duration.ofMinutes(200))).isEqualByComparingTo("80.00");
    }
}
