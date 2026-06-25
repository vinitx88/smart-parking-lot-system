package com.parkinglot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

/**
 * A physical parking spot of a given size on a given floor.
 *
 * <p><strong>Concurrency:</strong> the {@link #status} is the contended field — two
 * vehicles arriving at the same instant must never be assigned the same spot. Two
 * defenses are in place:
 * <ul>
 *   <li>{@link Version} optimistic locking, which makes a lost update fail loudly; and</li>
 *   <li>a conditional atomic UPDATE in the repository
 *       ({@code ... SET status = OCCUPIED WHERE id = ? AND status = AVAILABLE})
 *       so that exactly one transaction can claim a given spot.</li>
 * </ul>
 */
@Entity
@Table(
        name = "parking_spot",
        uniqueConstraints = @UniqueConstraint(columnNames = "spot_number"),
        indexes = {
                // Speeds up "find an available spot of type X" — the hot path on entry.
                @Index(name = "idx_spot_type_status", columnList = "spot_type,status")
        }
)
public class ParkingSpot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "spot_number", nullable = false)
    private String spotNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "spot_type", nullable = false, length = 20)
    private SpotType spotType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SpotStatus status = SpotStatus.AVAILABLE;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "floor_id", nullable = false)
    private Floor floor;

    @Version
    private Long version;

    protected ParkingSpot() {
        // for JPA
    }

    public ParkingSpot(String spotNumber, SpotType spotType, Floor floor) {
        this.spotNumber = spotNumber;
        this.spotType = spotType;
        this.floor = floor;
        this.status = SpotStatus.AVAILABLE;
    }

    public void occupy() {
        this.status = SpotStatus.OCCUPIED;
    }

    public void free() {
        this.status = SpotStatus.AVAILABLE;
    }

    public boolean isAvailable() {
        return status == SpotStatus.AVAILABLE;
    }

    public Long getId() {
        return id;
    }

    public String getSpotNumber() {
        return spotNumber;
    }

    public SpotType getSpotType() {
        return spotType;
    }

    public SpotStatus getStatus() {
        return status;
    }

    public Floor getFloor() {
        return floor;
    }

    public Long getVersion() {
        return version;
    }
}
