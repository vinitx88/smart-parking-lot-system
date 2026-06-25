package com.parkinglot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A single floor of the parking lot. Spots reference their floor; we keep the
 * relationship unidirectional (spot -&gt; floor) to avoid loading every spot when a
 * floor is fetched.
 */
@Entity
@Table(name = "floor", uniqueConstraints = @UniqueConstraint(columnNames = "floor_number"))
public class Floor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "floor_number", nullable = false)
    private int floorNumber;

    @Column(nullable = false)
    private String name;

    protected Floor() {
        // for JPA
    }

    public Floor(int floorNumber, String name) {
        this.floorNumber = floorNumber;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public int getFloorNumber() {
        return floorNumber;
    }

    public String getName() {
        return name;
    }
}
