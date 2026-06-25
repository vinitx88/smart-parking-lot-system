package com.parkinglot.repository;

import com.parkinglot.model.ParkingSpot;
import com.parkinglot.model.SpotStatus;
import com.parkinglot.model.SpotType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, Long> {

    /**
     * Candidate available spots of a given size, ordered so the lowest floor /
     * lowest spot number is preferred. We fetch a small batch of ids (not just one)
     * so the allocator can retry the next candidate if a racing thread claims the
     * first one — see {@link #claimSpot(Long)}.
     */
    @Query("""
            SELECT s.id FROM ParkingSpot s
            WHERE s.spotType = :spotType AND s.status = com.parkinglot.model.SpotStatus.AVAILABLE
            ORDER BY s.floor.floorNumber ASC, s.spotNumber ASC
            """)
    List<Long> findAvailableSpotIds(@Param("spotType") SpotType spotType, Pageable pageable);

    /**
     * Atomically claim a spot: flip it to OCCUPIED <em>only if</em> it is still
     * AVAILABLE. The {@code AND status = AVAILABLE} guard makes this a compare-and-set
     * at the database level, so when two transactions race for the same spot exactly
     * one sees a row count of 1; the loser gets 0 and moves on.
     *
     * @return number of rows updated (1 = claimed by us, 0 = already taken)
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE ParkingSpot s
            SET s.status = com.parkinglot.model.SpotStatus.OCCUPIED
            WHERE s.id = :id AND s.status = com.parkinglot.model.SpotStatus.AVAILABLE
            """)
    int claimSpot(@Param("id") Long id);

    long countByStatus(SpotStatus status);

    long countBySpotTypeAndStatus(SpotType spotType, SpotStatus status);
}
