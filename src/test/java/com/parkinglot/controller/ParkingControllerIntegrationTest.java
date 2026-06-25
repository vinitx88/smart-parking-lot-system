package com.parkinglot.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parkinglot.dto.EntryRequest;
import com.parkinglot.dto.ExitRequest;
import com.parkinglot.model.Floor;
import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.SpotType;
import com.parkinglot.model.VehicleType;
import com.parkinglot.repository.FloorRepository;
import com.parkinglot.repository.ParkingSpotRepository;
import com.parkinglot.repository.ParkingTicketRepository;
import com.parkinglot.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests over the real HTTP layer (controller -> service -> JPA -> H2),
 * covering the happy path and the main error responses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ParkingControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ParkingSpotRepository spotRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private ParkingTicketRepository ticketRepository;

    private Floor floor;

    @BeforeEach
    void cleanLot() {
        ticketRepository.deleteAll();
        vehicleRepository.deleteAll();
        spotRepository.deleteAll();
        floorRepository.deleteAll();
        floor = floorRepository.save(new Floor(1, "Level 1"));
    }

    private void seedSpots(SpotType type, int count) {
        List<ParkingSpot> spots = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            spots.add(new ParkingSpot(type.name() + "-" + i, type, floor));
        }
        spotRepository.saveAll(spots);
    }

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }

    @Test
    void entryThenExitHappyPath() throws Exception {
        seedSpots(SpotType.COMPACT, 2);

        // --- entry ---
        MvcResult entry = mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EntryRequest("KA01AB1234", VehicleType.CAR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketNumber").isNotEmpty())
                .andExpect(jsonPath("$.spotType").value("COMPACT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        String ticketNumber = objectMapper.readTree(entry.getResponse().getContentAsString())
                .get("ticketNumber").asText();

        // --- exit (immediate -> within grace period -> free) ---
        mockMvc.perform(post("/api/v1/parking/exit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ExitRequest(ticketNumber))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.fee").value(0.00));

        // Spot is free again.
        mockMvc.perform(get("/api/v1/parking/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSpots").value(2))
                .andExpect(jsonPath("$.occupiedSpots").value(0));
    }

    @Test
    void doubleEntryForSameVehicleIsRejected() throws Exception {
        seedSpots(SpotType.COMPACT, 2);
        String body = json(new EntryRequest("KA02CD5678", VehicleType.CAR));

        mockMvc.perform(post("/api/v1/parking/entry").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/parking/entry").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void entryFailsWhenLotIsFull() throws Exception {
        seedSpots(SpotType.COMPACT, 1); // only one car spot

        mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EntryRequest("CAR-A", VehicleType.CAR))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EntryRequest("CAR-B", VehicleType.CAR))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("full")));
    }

    @Test
    void busCannotUseACompactSpot() throws Exception {
        seedSpots(SpotType.COMPACT, 5); // no LARGE spots at all

        mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EntryRequest("BUS-1", VehicleType.BUS))))
                .andExpect(status().isConflict());
    }

    @Test
    void motorcyclePrefersMotorcycleSpotOverCompact() throws Exception {
        seedSpots(SpotType.MOTORCYCLE, 1);
        seedSpots(SpotType.COMPACT, 1);

        mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EntryRequest("BIKE-1", VehicleType.MOTORCYCLE))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.spotType").value("MOTORCYCLE"));
    }

    @Test
    void exitWithUnknownTicketReturns404() throws Exception {
        mockMvc.perform(post("/api/v1/parking/exit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ExitRequest("TKT-NOPE"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidEntryBodyReturns400() throws Exception {
        // blank plate violates @NotBlank
        mockMvc.perform(post("/api/v1/parking/entry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"\",\"vehicleType\":\"CAR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void availabilityReflectsTypeBreakdown() throws Exception {
        seedSpots(SpotType.MOTORCYCLE, 2);
        seedSpots(SpotType.COMPACT, 3);
        seedSpots(SpotType.LARGE, 1);

        MvcResult result = mockMvc.perform(get("/api/v1/parking/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSpots").value(6))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("byType").get("COMPACT").get("total").asInt()).isEqualTo(3);
    }
}
