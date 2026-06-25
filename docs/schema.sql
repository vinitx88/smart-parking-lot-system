-- =====================================================================
-- Smart Parking Lot — relational schema (PostgreSQL dialect)
--
-- This is the canonical data model. At runtime Hibernate generates an
-- equivalent schema from the JPA entities (ddl-auto), so this file is the
-- human-readable reference and the basis for a production migration
-- (e.g. Flyway/Liquibase). Run it as-is against PostgreSQL if you prefer
-- to manage the schema explicitly (set jpa.hibernate.ddl-auto=validate).
-- =====================================================================

-- ---------------------------------------------------------------------
-- floor: one row per physical level of the lot.
-- ---------------------------------------------------------------------
CREATE TABLE floor (
    id            BIGSERIAL PRIMARY KEY,
    floor_number  INTEGER      NOT NULL,
    name          VARCHAR(255) NOT NULL,
    CONSTRAINT uq_floor_number UNIQUE (floor_number)
);

-- ---------------------------------------------------------------------
-- parking_spot: one row per physical spot. `status` is the hot, contended
-- column updated on every entry/exit. `version` powers JPA optimistic
-- locking; the (spot_type, status) index serves the "find a free spot of
-- size X" query on the entry path.
-- ---------------------------------------------------------------------
CREATE TABLE parking_spot (
    id          BIGSERIAL PRIMARY KEY,
    spot_number VARCHAR(255) NOT NULL,
    spot_type   VARCHAR(20)  NOT NULL,   -- MOTORCYCLE | COMPACT | LARGE
    status      VARCHAR(20)  NOT NULL,   -- AVAILABLE | OCCUPIED | OUT_OF_SERVICE
    floor_id    BIGINT       NOT NULL,
    version     BIGINT,
    CONSTRAINT uq_spot_number UNIQUE (spot_number),
    CONSTRAINT fk_spot_floor  FOREIGN KEY (floor_id) REFERENCES floor (id),
    CONSTRAINT chk_spot_type   CHECK (spot_type IN ('MOTORCYCLE','COMPACT','LARGE')),
    CONSTRAINT chk_spot_status CHECK (status IN ('AVAILABLE','OCCUPIED','OUT_OF_SERVICE'))
);

CREATE INDEX idx_spot_type_status ON parking_spot (spot_type, status);

-- ---------------------------------------------------------------------
-- vehicle: one row per distinct license plate (created on first entry).
-- ---------------------------------------------------------------------
CREATE TABLE vehicle (
    id            BIGSERIAL PRIMARY KEY,
    license_plate VARCHAR(255) NOT NULL,
    vehicle_type  VARCHAR(20)  NOT NULL,  -- MOTORCYCLE | CAR | BUS
    CONSTRAINT uq_license_plate UNIQUE (license_plate),
    CONSTRAINT chk_vehicle_type CHECK (vehicle_type IN ('MOTORCYCLE','CAR','BUS'))
);

-- ---------------------------------------------------------------------
-- parking_ticket: one parking session. Created ACTIVE on check-in,
-- finalized to PAID with an exit_time and fee on check-out.
-- ---------------------------------------------------------------------
CREATE TABLE parking_ticket (
    id            BIGSERIAL PRIMARY KEY,
    ticket_number VARCHAR(255) NOT NULL,
    vehicle_id    BIGINT       NOT NULL,
    spot_id       BIGINT       NOT NULL,
    entry_time    TIMESTAMP    NOT NULL,
    exit_time     TIMESTAMP,
    status        VARCHAR(20)  NOT NULL,  -- ACTIVE | PAID
    fee           NUMERIC(12,2),
    CONSTRAINT uq_ticket_number UNIQUE (ticket_number),
    CONSTRAINT fk_ticket_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicle (id),
    CONSTRAINT fk_ticket_spot    FOREIGN KEY (spot_id)    REFERENCES parking_spot (id),
    CONSTRAINT chk_ticket_status CHECK (status IN ('ACTIVE','PAID'))
);

-- Fast lookup of a vehicle's open session (and a guard against double-entry).
CREATE INDEX idx_ticket_vehicle_status ON parking_ticket (vehicle_id, status);

-- Optional hard guarantee that a vehicle has at most one ACTIVE ticket.
-- (PostgreSQL partial unique index; enable in production for an extra safety net.)
-- CREATE UNIQUE INDEX uq_one_active_ticket_per_vehicle
--     ON parking_ticket (vehicle_id) WHERE status = 'ACTIVE';
