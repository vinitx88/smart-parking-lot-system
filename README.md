# Smart Parking Lot System

Backend / low-level design for a multi-floor smart parking lot. The system allocates a
spot to each incoming vehicle based on its size, records check-in / check-out times,
calculates the fee on exit, and exposes real-time availability — and it stays correct
when many vehicles enter or exit at the same instant.

Built with **Java 21 · Spring Boot 3.3 · Spring Data JPA · Gradle**. Runs out of the box
on an in-memory **H2** database; switch to **PostgreSQL** with one profile flag.

---

## Table of contents

1. [Quick start](#quick-start)
2. [REST API](#rest-api)
3. [Data model](#data-model)
4. [Spot-allocation algorithm](#spot-allocation-algorithm)
5. [Fee-calculation logic](#fee-calculation-logic)
6. [Concurrency handling](#concurrency-handling)
7. [Architecture & project layout](#architecture--project-layout)
8. [Testing](#testing)
9. [Design decisions & trade-offs](#design-decisions--trade-offs)
10. [Possible extensions](#possible-extensions)

---

## Quick start

Requirements: **JDK 21** (the Gradle build pins the toolchain to Java 21). No local
Gradle install needed — use the wrapper.

```bash
# run the test suite (unit + integration + concurrency)
./gradlew test

# start the API (in-memory H2, seeds 3 floors / 54 spots on first boot)
./gradlew bootRun
# -> http://localhost:8080

# run on another port if 8080 is taken
./gradlew bootRun --args='--server.port=8081'
```

Browse the database while it runs at `http://localhost:8080/h2-console`
(JDBC URL `jdbc:h2:mem:parkinglot`, user `sa`, empty password).

**PostgreSQL instead of H2:**

```bash
DB_URL=jdbc:postgresql://localhost:5432/parkinglot \
DB_USERNAME=parkinglot DB_PASSWORD=secret \
./gradlew bootRun --args='--spring.profiles.active=prod'
```

---

## REST API

Base path: `/api/v1/parking`

| Method | Path                      | Purpose                                   | Success |
|--------|---------------------------|-------------------------------------------|---------|
| `POST` | `/entry`                  | Check a vehicle in (allocate + ticket)    | `201`   |
| `POST` | `/exit`                   | Check a vehicle out (fee + free spot)     | `200`   |
| `GET`  | `/tickets/{ticketNumber}` | Look up a ticket                          | `200`   |
| `GET`  | `/availability`           | Real-time availability snapshot           | `200`   |

### Check in

```bash
curl -X POST http://localhost:8080/api/v1/parking/entry \
  -H 'Content-Type: application/json' \
  -d '{"licensePlate":"KA01AB1234","vehicleType":"CAR"}'
```

```json
{
  "ticketNumber": "TKT-C26561F5",
  "licensePlate": "KA01AB1234",
  "vehicleType": "CAR",
  "spotNumber": "F1-C01",
  "spotType": "COMPACT",
  "floorNumber": 1,
  "entryTime": "2026-06-25T15:40:42.124882Z",
  "status": "ACTIVE"
}
```

`vehicleType` is one of `MOTORCYCLE`, `CAR`, `BUS`.

### Check out

```bash
curl -X POST http://localhost:8080/api/v1/parking/exit \
  -H 'Content-Type: application/json' \
  -d '{"ticketNumber":"TKT-C26561F5"}'
```

```json
{
  "ticketNumber": "TKT-C26561F5",
  "licensePlate": "KA01AB1234",
  "spotNumber": "F1-C01",
  "entryTime": "2026-06-25T15:40:42.124882Z",
  "exitTime":  "2026-06-25T17:05:42.350957Z",
  "durationMinutes": 85,
  "fee": 50.00,
  "status": "PAID"
}
```

### Availability

```bash
curl http://localhost:8080/api/v1/parking/availability
```

```json
{
  "totalSpots": 54,
  "availableSpots": 51,
  "occupiedSpots": 3,
  "byType": {
    "MOTORCYCLE": { "available": 14, "occupied": 1, "total": 15 },
    "COMPACT":    { "available": 29, "occupied": 1, "total": 30 },
    "LARGE":      { "available": 8,  "occupied": 1, "total": 9  }
  }
}
```

### Error responses

Every failure returns a uniform body with the right HTTP status:

| Situation                              | Status | Exception                        |
|----------------------------------------|--------|----------------------------------|
| No compatible spot free                | `409`  | `ParkingLotFullException`        |
| Vehicle already has an active ticket   | `409`  | `VehicleAlreadyParkedException`  |
| Checking out an already-closed ticket  | `409`  | `TicketAlreadyClosedException`   |
| Unknown ticket number                  | `404`  | `TicketNotFoundException`        |
| Invalid / malformed request body       | `400`  | validation                       |

```json
{
  "timestamp": "2026-06-25T15:40:53.639Z",
  "status": 409,
  "error": "Conflict",
  "message": "Vehicle BIKE-9 is already parked and has an active ticket.",
  "details": []
}
```

---

## Data model

Four tables. A `floor` has many `parking_spot`s; a parking session links a `vehicle` to
a `parking_spot` via a `parking_ticket`. Full DDL with constraints and indexes is in
[`docs/schema.sql`](docs/schema.sql); JPA also generates an equivalent schema at runtime.

```mermaid
erDiagram
    FLOOR ||--o{ PARKING_SPOT : has
    VEHICLE ||--o{ PARKING_TICKET : "is billed via"
    PARKING_SPOT ||--o{ PARKING_TICKET : "is used by"

    FLOOR {
        bigint id PK
        int    floor_number UK
        string name
    }
    PARKING_SPOT {
        bigint id PK
        string spot_number UK
        enum   spot_type "MOTORCYCLE|COMPACT|LARGE"
        enum   status    "AVAILABLE|OCCUPIED|OUT_OF_SERVICE"
        bigint floor_id FK
        bigint version "optimistic lock"
    }
    VEHICLE {
        bigint id PK
        string license_plate UK
        enum   vehicle_type "MOTORCYCLE|CAR|BUS"
    }
    PARKING_TICKET {
        bigint  id PK
        string  ticket_number UK
        bigint  vehicle_id FK
        bigint  spot_id FK
        instant entry_time
        instant exit_time
        enum    status "ACTIVE|PAID"
        decimal fee
    }
```

Key points:

- **`parking_spot.status`** is the single source of truth for availability — there is no
  separate counter to drift out of sync. Availability is always derived by counting.
- **`(spot_type, status)` index** makes "find a free spot of size X" — the hot path on
  every entry — an index scan, not a full table scan.
- **`parking_spot.version`** backs JPA optimistic locking (see
  [Concurrency](#concurrency-handling)).
- **Money** is stored as `NUMERIC(12,2)` / `BigDecimal`, never a float.
- **Times** are stored as UTC `Instant`s.

---

## Spot-allocation algorithm

Implemented in [`BestFitAllocationStrategy`](src/main/java/com/parkinglot/service/allocation/BestFitAllocationStrategy.java),
behind the [`SpotAllocationStrategy`](src/main/java/com/parkinglot/service/allocation/SpotAllocationStrategy.java)
interface (Strategy pattern — swap the policy by providing a different bean).

**Vehicle ↔ spot fit** — each vehicle type declares the spot sizes it can use, smallest
acceptable first (see [`VehicleType`](src/main/java/com/parkinglot/model/VehicleType.java)):

| Vehicle      | Can use (in preference order)        |
|--------------|--------------------------------------|
| `MOTORCYCLE` | `MOTORCYCLE` → `COMPACT` → `LARGE`   |
| `CAR`        | `COMPACT` → `LARGE`                  |
| `BUS`        | `LARGE`                              |

**Policy: best-fit, lowest-floor-first.** Walk the vehicle's compatible sizes from
smallest to largest; within a size, prefer the lowest floor then lowest spot number. So a
motorcycle takes a motorcycle spot when one exists and only spills into a compact/large
spot when its own size is full — keeping big spots free for big vehicles.

```
allocate(vehicleType):
  for spotType in vehicleType.compatibleSpotTypes():     # smallest first
      candidates = first N AVAILABLE spot ids of spotType, ordered by (floor, number)
      for id in candidates:
          if claimSpot(id) == 1:        # atomic compare-and-set, see below
              return that spot
  return EMPTY                            # -> ParkingLotFullException
```

The allocator fetches a small **batch** of candidate ids rather than a single one, so if a
racing thread grabs the first candidate it simply tries the next without re-querying.

---

## Fee-calculation logic

Implemented in [`FeeService`](src/main/java/com/parkinglot/service/fee/FeeService.java) +
[`HourlyRateFeeStrategy`](src/main/java/com/parkinglot/service/fee/HourlyRateFeeStrategy.java)
(Strategy pattern — one strategy bound per vehicle type, so pricing can vary by vehicle and
new schemes can be added without touching callers).

```
fee = baseFee(vehicleType) + ceil(parkedMinutes / 60) * hourlyRate(vehicleType)
```

- Any **partial hour rounds up** to a full hour (15 min over still bills an hour) — how
  real lots charge.
- A configurable **grace period** (default 15 min) means very short stays are free.
- Rates live in [`application.yml`](src/main/resources/application.yml) under
  `parkinglot.tariff.*`, bound to
  [`TariffProperties`](src/main/java/com/parkinglot/config/TariffProperties.java) — re-price
  the lot without recompiling.

Default rate card:

| Vehicle      | Base fee | Per started hour |
|--------------|----------|------------------|
| `MOTORCYCLE` | 10       | 5                |
| `CAR`        | 20       | 15               |
| `BUS`        | 50       | 40               |

Example: a car parked 85 minutes → `20 + ceil(85/60)*15 = 20 + 2*15 = 50.00`.

---

## Concurrency handling

The design requirement that drives everything else: **multiple vehicles entering or
exiting at the same instant must never be assigned the same spot, and the lot must never
be over-filled.** Two independent defenses, neither of which takes a coarse global lock:

### 1. Atomic compare-and-set claim (primary)

Claiming a spot is a single conditional `UPDATE`
([`ParkingSpotRepository.claimSpot`](src/main/java/com/parkinglot/repository/ParkingSpotRepository.java)):

```sql
UPDATE parking_spot
   SET status = 'OCCUPIED'
 WHERE id = :id AND status = 'AVAILABLE';
```

The `AND status = 'AVAILABLE'` guard turns this into a database-level compare-and-set. When
two transactions race for the same row, the database serializes them on the row lock:
exactly one sees **1 row updated** (it won the spot); the other sees **0** and the allocator
moves on to the next candidate. No two vehicles can ever receive the same spot, and the
work happens at row granularity so unrelated spots are claimed fully in parallel.

```
Thread A ─ claimSpot(7) ─► 1 row  ✔ parks in spot 7
Thread B ─ claimSpot(7) ─► 0 rows ✘ tries spot 8 ─► 1 row ✔ parks in spot 8
```

### 2. Optimistic locking (backstop)

`ParkingSpot` carries a JPA `@Version` column, so any *other* lost-update path (e.g.
freeing a spot on exit) fails loudly with an `OptimisticLockException` rather than silently
clobbering state.

### 3. Transactions for atomicity

Each check-in / check-out runs in a single `@Transactional` unit. If anything after the
claim fails, the transaction rolls back and the claim is undone — a spot is never leaked in
the `OCCUPIED` state.

### Proven by test

[`ParkingServiceConcurrencyTest`](src/test/java/com/parkinglot/service/ParkingServiceConcurrencyTest.java)
fires **30 vehicles simultaneously at a 10-spot lot** (released together via a
`CountDownLatch`) and asserts: exactly 10 succeed, 20 get `ParkingLotFull`, no spot number
is handed out twice, and the lot ends exactly full.

> **Why not `synchronized` or a single lock?** A global lock serializes *all* entries and
> doesn't survive multiple app instances. The atomic DB claim is correct under true
> parallelism and across a horizontally-scaled deployment, because the database is the
> shared point of coordination.

---

## Architecture & project layout

Layered: **controller → service → repository → entity**, with allocation and fee policies
isolated behind Strategy interfaces.

```
src/main/java/com/parkinglot/
├── SmartParkingLotApplication.java
├── controller/      REST endpoints (ParkingController)
├── dto/             request/response records (EntryRequest, TicketResponse, …)
├── service/
│   ├── ParkingService.java          orchestration: entry, exit, availability
│   ├── allocation/                  SpotAllocationStrategy + BestFitAllocationStrategy
│   └── fee/                         FeeService + FeeCalculationStrategy + HourlyRateFeeStrategy
├── repository/      Spring Data JPA repos (+ atomic claim query)
├── model/           JPA entities (Floor, ParkingSpot, Vehicle, ParkingTicket) + enums
├── config/          TariffProperties, AppConfig (Clock), DataInitializer (seed)
└── exception/       domain exceptions + GlobalExceptionHandler (@RestControllerAdvice)

src/main/resources/application.yml     H2 default + `prod` PostgreSQL profile + tariff
docs/schema.sql                        canonical relational schema (PostgreSQL dialect)
src/test/java/...                      unit + integration + concurrency tests
```

---

## Testing

```bash
./gradlew test
```

**19 tests**, covering:

- `HourlyRateFeeStrategyTest` — fee math, rounding, zero/negative durations.
- `FeeServiceTest` — per-vehicle-type pricing and the grace-period rule.
- `ParkingControllerIntegrationTest` — full HTTP flow (entry → exit → availability), plus
  every error path: double entry, full lot, bus-in-compact rejection, motorcycle best-fit,
  unknown ticket, invalid body.
- `ParkingServiceConcurrencyTest` — the 30-vehicles-into-10-spots race described above.

---

## Design decisions & trade-offs

- **DB-level atomic claim over application locks** — correct under real parallelism and
  across multiple app instances; the database is the natural coordination point. Trade-off:
  contention is resolved by retrying the next candidate rather than queueing.
- **Availability is derived, never counted-and-stored** — a status counter would be a second
  source of truth that can drift; counting against an indexed column is cheap and always
  correct. If counts ever become a read bottleneck, a cached/materialized counter is the
  next step.
- **Strategy pattern for allocation and fees** — the two pieces most likely to change
  (where to put a car; how to price a stay) are swappable without touching orchestration.
- **Externalized tariff config** — re-pricing is a config change, not a deployment.
- **`Instant` + injectable `Clock`** — UTC everywhere and deterministic, testable fees.
- **Spot/vehicle compatibility on the enum** — fit rules live in one obvious place
  (`VehicleType`) rather than scattered through `if/else` in the allocator.

---

## Possible extensions

- **Reservations / pricing tiers** — EV-charging spots, handicap spots, weekend/peak rates
  (new `FeeCalculationStrategy` implementations).
- **Payments** — integrate a gateway at check-out; persist payment records against tickets.
- **Partial-unique guarantee** — enable the commented PostgreSQL partial unique index in
  `schema.sql` to make "at most one active ticket per vehicle" a hard DB constraint.
- **Events / WebSocket** — push availability changes to entry-gate displays in real time.
- **Operational endpoints** — mark a spot `OUT_OF_SERVICE`, admin reporting, occupancy
  history.
```
