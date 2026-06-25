package com.parkinglot;

import com.parkinglot.config.TariffProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the Smart Parking Lot backend.
 *
 * <p>The system manages a multi-floor parking lot: it allocates a spot to an incoming
 * vehicle based on its size, records check-in/check-out times, calculates fees on exit,
 * and exposes real-time availability — all while remaining correct under concurrent access.
 */
@SpringBootApplication
@EnableConfigurationProperties(TariffProperties.class)
public class SmartParkingLotApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartParkingLotApplication.class, args);
    }
}
