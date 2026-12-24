# Kakum Lodge booking API: test plan

> **Kakum Lodge API test plan** · Version 2.1 · **Last updated: 24 Dec 2026** · Owner: Suraj Mohammed (QA)

| Version | Date | Change |
| --- | --- | --- |
| 1.0 | 23 Dec 2026 | First plan, written before the tests |
| 2.0 | 24 Dec 2026 | Test case IDs, types, preconditions and request data; requirements traced to tests |
| 2.1 | 24 Dec 2026 | Renamed from `docs/test-strategy.md` to `TESTPLAN.md`. Version 1.0 was committed as `docs/test-strategy.md` in commit `0e5e4ec`, before the first test (`feafc6c`) |

Written so another QA engineer can run every check without asking. Each test case has an ID
(`TC-API-001` to `TC-API-060`), and each ID names the automated test that runs it.

## 1. Introduction

Kakum Lodge rents out cabins. Its Spring Boot booking API lets the front desk manage cabins and
bookings, and lets a guest book a cabin for a date range. Two promises matter most to the
business:

- **A repeated request never creates a duplicate booking** (retry safety).
- **A guest can never book nights that are already taken** (overlap check).

Neither was checked automatically before this suite. The last untested release double-booked a
guest into an occupied cabin.

**API under test:** `spring-web-c-kakum-lodge` at commit `e4af5b4`
(`github.com/suraj-mohammed-amalitech/spring-web-c-kakum-lodge`). It is tested from the outside,
over HTTP only. Its code is never changed to make a test pass.

**Contract:** the API's OpenAPI spec at that commit. A copy is kept at
`src/test/resources/openapi.json`, so the tests check what was agreed, not whatever the running
API describes.

### Requirements

| ID | Requirement | Source |
| --- | --- | --- |
| REQ-CAB | The front desk can list, read, create, change and delete cabins | OpenAPI: `/api/cabins` |
| REQ-BKG | The front desk can list, read, make, change and cancel bookings | OpenAPI: `/api/bookings` |
| REQ-GST | A guest can book a cabin and gets the booking, its price and a `Location`; invalid input is refused with `400` | OpenAPI: `/api/cabins/{cabinId}/bookings` |
| REQ-RTY | Repeating a create with the same `Idempotency-Key` never creates a second booking | Brief: retry safety |
| REQ-OVL | A guest booking that overlaps an existing one is refused with `409` | Brief: overlap check |
| REQ-HIS | A booking's history lists what happened to it, in order | OpenAPI: `/api/bookings/{id}/history` |
| REQ-AVL | A guest can search for cabins free for given dates and party size | OpenAPI: `/api/availability` |
| REQ-CON | Every response matches the contract: status, headers and body shape; new fields break nothing | Brief: seasonal pricing note |

## 2. Scope and objectives

**In scope:** all 13 operations in the contract (GET, POST, PUT and DELETE), their happy paths,
validation errors, unknown ids, overlapping dates and repeated creates.

**Out of scope:**

- **Load and performance.** No test measures response times or behaviour under load.
- **Security.** The API has no logins, so there is nothing to test for authentication.
- **Restarts.** Data is in memory; what happens across a restart is not tested.
- **The API's unit tests and UI.** They belong to the API's repo; this suite only tests over HTTP.

**Objectives, and when testing is done:**

- Every status the contract lists for every operation is returned by at least one test.
- Retry safety (TC-API-038) and overlap rejection (TC-API-042) pass.
- All 60 test cases pass in the pipeline, and the Allure report is published.

## 3. Test approach and technique

- **Positive, negative and edge cases** for every endpoint. Edges are the limits: check-out on
  the check-in day, a key one character too short, one guest more than the cabin sleeps,
  back-to-back stays.
- **Black-box, automated in REST Assured**, each test written as given / when / then.
- **Every response is checked in four ways, not only the status code:**
  1. **Status code**, and that it is one the contract lists for that operation. A status the
     spec does not document fails the test.
  2. **Headers:** `Content-Type: application/json` on every body; `Location` on every `201`,
     pointing at the new resource; `Idempotent-Replayed: true` only on a replayed guest booking.
  3. **Body against the contract:** validated against the schema the spec gives for that
     operation and status (`OpenApiContract.assertMatches`). Wrong types, wrong shapes and
     wrong error bodies fail.
  4. **The values that matter:** the fields the scenario is about, such as the dates, the price,
     or which field an error names.
- **Never the whole raw payload.** Seasonal pricing may add fields. The schemas allow extra
  properties, so a new field fails nothing that is not about it.
- **Errors share one shape:** `timestamp`, `status`, `error`, `message` and `fields`, with
  `fields` naming each input at fault for a `400` (`ApiErrors`).
- **Data-driven where cases differ only in their input.** Fixed inputs and expected results live
  as JSON in `src/test/resources/testdata/` and feed a `@ParameterizedTest`. Values that must
  change every run (unique names, idempotency keys, dates) are generated in code (`TestData`).

## 4. Endpoints

| Method | Path | User | Statuses in the contract | Test cases |
| --- | --- | --- | --- | --- |
| GET | `/api/cabins` | Front desk | 200 | 001 |
| GET | `/api/cabins/{id}` | Front desk | 200, 404 | 002–003 |
| POST | `/api/cabins` | Front desk | 201, 400 | 004–005 |
| PUT | `/api/cabins/{id}` | Front desk | 200, 400, 404 | 006–008 |
| DELETE | `/api/cabins/{id}` | Front desk | 204, 404 | 009–010 |
| GET | `/api/bookings` (optional `?cabinId=`) | Front desk | 200 | 011–012 |
| GET | `/api/bookings/{id}` | Front desk | 200, 404 | 013–014, 026 |
| POST | `/api/bookings` | Front desk | 201, 400, 404 | 015–019 |
| PUT | `/api/bookings/{id}` | Front desk | 200, 400, 404 | 020–022 |
| DELETE | `/api/bookings/{id}` | Front desk | 204, 404 | 023–024 |
| POST | `/api/cabins/{cabinId}/bookings` | Guest | 201, 400, 404, 409, 422 | 025, 027–044, 053–060 |
| GET | `/api/bookings/{id}/history` | Guest, front desk | 200, 400, 404 | 045–047 |
| GET | `/api/availability` | Guest | 200, 400 | 048–052 |

## 5. Test data and preconditions

The API keeps its data in memory and has no reset endpoint. So that tests never depend on each
other or on the order they run in:

- **Unless a row says otherwise**, the API is running, every request sends
  `Content-Type: application/json`, and the test first creates **its own cabin C**
  (`POST /api/cabins`: sleeps `4`, nightly rate `1000.00`). No two tests book the same cabin.
- **No test relies on the seeded cabins or bookings.**
- **Dates are relative to the run date.** `D8` means 8 days after one year from today, so stays
  are always in the future and never go stale. `D8–D11` is three nights, costing `3000.00`.
- **A guest booking** (`G`) is `{checkIn, checkOut, guests: 2, guestName: "Kofi Boateng",
  phone: "+233 24 412 3456"}` with a new `Idempotency-Key` (a random UUID), unless reusing a key
  is the point of the test.
- **A front-desk booking** (`F`) is `{cabinId, checkIn, checkOut, guests: 2,
  guestName: "Ama Mensah", phone: "0244123456"}`.
- **Unknown id:** `999999999`, an id the API never hands out.

## 6. Test cases

Type is **Positive** (valid input, the happy path), **Negative** (invalid input must be refused)
or **Edge** (values at the limits). Every expected result also includes the contract check in
section 3.

### Cabins: `CabinsApiTest` (REQ-CAB)

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-API-001 | GET `/api/cabins` | List cabins | Positive | Cabin C exists | none | **200**, list contains C | `ListCabins.listsTheCabins` |
| TC-API-002 | GET `/api/cabins/{id}` | Read a cabin | Positive | Cabin C exists | id of C | **200**, C's id, name, sleeps `4`, rate `1000.00` | `GetCabin.returnsTheCabin` |
| TC-API-003 | GET `/api/cabins/{id}` | Read an unknown cabin | Negative | none | id `999999999` | **404**, error shape, "Cabin 999999999 not found" | `GetCabin.unknownCabinIsNotFound` |
| TC-API-004 | POST `/api/cabins` | Create a cabin | Positive | none | unique name, sleeps 4, rate 1000.00 | **201**, `Location` ends `/api/cabins/{id}`, a GET there returns it | `CreateCabin.createsACabin` |
| TC-API-005 | POST `/api/cabins` | Create with invalid fields | Negative | none | name `" "`, sleeps `0`, no rate | **400**, `fields` names `name`, `sleeps`, `nightlyRate` | `CreateCabin.rejectsInvalidInput` |
| TC-API-006 | PUT `/api/cabins/{id}` | Change a cabin | Positive | Cabin C exists | "Renamed cabin", sleeps 3, rate 1100.00 | **200** with new values; a later GET shows them | `ChangeCabin.changesACabin` |
| TC-API-007 | PUT `/api/cabins/{id}` | Change an unknown cabin | Negative | none | id `999999999`, valid body | **404**, error shape | `ChangeCabin.unknownCabinIsNotFound` |
| TC-API-008 | PUT `/api/cabins/{id}` | Change with invalid values | Negative | Cabin C exists | name `""`, sleeps `0`, rate `-1` | **400** naming all three; C unchanged (sleeps still 4) | `ChangeCabin.rejectsInvalidValues` |
| TC-API-009 | DELETE `/api/cabins/{id}` | Delete a cabin | Positive | Cabin C exists | id of C | **204**, no body; a later GET is **404** | `DeleteCabin.deletesACabin` |
| TC-API-010 | DELETE `/api/cabins/{id}` | Delete an unknown cabin | Negative | none | id `999999999` | **404**, error shape | `DeleteCabin.unknownCabinIsNotFound` |

### Front-desk bookings: `FrontDeskBookingsApiTest` (REQ-BKG)

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-API-011 | GET `/api/bookings` | List all bookings | Positive | Booking B on C, D8–D11 | none | **200**, list contains B | `ListBookings.listsAllBookings` |
| TC-API-012 | GET `/api/bookings?cabinId=` | List one cabin's bookings | Positive | Two bookings on C; one on another cabin | `cabinId` of C | **200**, exactly C's two bookings, all with C's `cabinId` | `ListBookings.listsOneCabinsBookings` |
| TC-API-013 | GET `/api/bookings/{id}` | Read a booking | Positive | Booking B on C, D8–D11 | id of B | **200**, all seven fields as booked | `GetBooking.returnsTheBooking` |
| TC-API-014 | GET `/api/bookings/{id}` | Read an unknown booking | Negative | none | id `999999999` | **404**, error shape | `GetBooking.unknownBookingIsNotFound` |
| TC-API-015 | POST `/api/bookings` | Make a booking | Positive | Cabin C exists | F on C, D8–D11 | **201**, `Location` ends `/api/bookings/{id}`, a GET there returns it | `MakeBooking.makesABooking` |
| TC-API-016 | POST `/api/bookings` | Book an unknown cabin | Negative | none | F, `cabinId` `999999999` | **404**, "Cabin 999999999 not found" | `MakeBooking.unknownCabinIsNotFound` |
| TC-API-017 | POST `/api/bookings` | Check-out on the check-in day | Edge | Cabin C exists | F on C, D8–D8 | **400**, "Check-out must be after check-in" | `MakeBooking.rejectsCheckOutNotAfterCheckIn` |
| TC-API-018 | POST `/api/bookings` | Missing fields, guests 0 | Negative | Cabin C exists | `{cabinId, guests: 0}` only | **400**, `fields` names `checkIn`, `checkOut`, `guests`, `guestName`, `phone` | `MakeBooking.rejectsMissingFields` |
| TC-API-019 | POST `/api/bookings` | Front desk books overlapping dates | Edge | Booking on C, D8–D11 | F on C, D9–D12 | **201**; C has 2 bookings. The front desk's contract allows it; only guests are refused | `MakeBooking.stillAcceptsAnOverlap` |
| TC-API-020 | PUT `/api/bookings/{id}` | Change a booking | Positive | Booking B on C, D8–D11 | F on C, D9–D13, guests 3 | **200** with new dates and guests; a later GET shows them | `ChangeBooking.changesABooking` |
| TC-API-021 | PUT `/api/bookings/{id}` | Change an unknown booking | Negative | none | id `999999999`, valid F | **404**, error shape | `ChangeBooking.unknownBookingIsNotFound` |
| TC-API-022 | PUT `/api/bookings/{id}` | Change with invalid values | Negative | Booking B on C | F with guests `0`, guestName `""` | **400** naming both; B unchanged (guests still 2) | `ChangeBooking.rejectsInvalidValues` |
| TC-API-023 | DELETE `/api/bookings/{id}` | Cancel a booking | Positive | Booking B on C | id of B | **204**, no body; a later GET is **404** | `CancelBooking.cancelsABooking` |
| TC-API-024 | DELETE `/api/bookings/{id}` | Cancel an unknown booking | Negative | none | id `999999999` | **404**, error shape | `CancelBooking.unknownBookingIsNotFound` |

### Guest booking: `GuestBookingApiTest` (REQ-GST)

All rows: POST `/api/cabins/{cabinId}/bookings`, except TC-API-026.

TC-API-030, 031, 032, 036, 037, 053–057 and 060 are **data-driven**: their inputs and expected field
live in `src/test/resources/testdata/invalid-guest-bookings.json`, and one `@ParameterizedTest`
(`rejectsAnInvalidBooking`) runs once per case. TC-API-058 and 059 test the other side of the
same limits: values exactly at a limit, from `testdata/valid-guest-bookings.json`, must be booked
(`acceptsAValueAtTheLimit`). A new case is a new JSON entry, with no Java change.

| ID | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- |
| TC-API-025 | Book a free cabin | Positive | Cabin C exists | G, D8–D11, new key | **201**, `Location` ends `/api/bookings/{id}`, no `Idempotent-Replayed`, fields as sent, `price.total` `3000.00` (3 nights × 1000.00) | `booksAFreeCabin` |
| TC-API-026 | Fetch the `Location` (GET `/api/bookings/{id}`) | Positive | Guest booking made on C | GET the `Location` | **200**, same booking, `price.total` `3000.00` | `theLocationReturnsTheBooking` |
| TC-API-027 | Book an unknown cabin | Negative | none | cabin `999999999`, G | **404**, "Cabin 999999999 not found" | `unknownCabinIsNotFound` |
| TC-API-028 | No `Idempotency-Key` | Negative | Cabin C exists | G, no key header | **400**, `fields` names `Idempotency-Key` | `requiresAKey` |
| TC-API-029 | Key one character too short | Edge | Cabin C exists | G, key `fifteen-chars-x` (15 chars; minimum 16) | **400**, `fields` names `Idempotency-Key` | `rejectsAShortKey` |
| TC-API-030 | Check-out on the check-in day | Edge | Cabin C exists | G, D8–D8 | **400**, `fields` names `checkOut` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-031 | Check-in in the past | Negative | Cabin C exists | G, a year ago | **400**, `fields.checkIn` "must not be in the past" | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-032 | One guest more than the cabin sleeps | Edge | C sleeps 4 | G, guests `5` | **400**, `fields.guests` starts "must be at most 4" | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-033 | Empty body | Negative | Cabin C exists | `{}` | **400**, `fields` names `checkIn`, `checkOut`, `guests`, `guestName`, `phone` | `rejectsMissingFields` |
| TC-API-034 | Body that is not JSON | Negative | Cabin C exists | `not json` | **400**, "Request body is missing or is not valid JSON" | `rejectsABodyThatIsNotJson` |
| TC-API-035 | Cabin id that is not a number | Negative | none | cabin `abc`, G | **400**, `fields` names `cabinId` | `rejectsACabinIdThatIsNotANumber` |
| TC-API-036 | Phone with letters | Negative | Cabin C exists | G, phone `024412abc` | **400**, `fields` names `phone` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-037 | Guest name one character too long | Edge | Cabin C exists | G, guestName 101 × `A` (maximum 100) | **400**, `fields` names `guestName` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-053 | Zero guests | Edge | Cabin C exists | G, guests `0` (minimum 1) | **400**, `fields` names `guests` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-054 | Negative number of guests | Negative | Cabin C exists | G, guests `-1` | **400**, `fields` names `guests` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-055 | Empty guest name | Negative | Cabin C exists | G, guestName `""` | **400**, `fields` names `guestName` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-056 | Check-out before check-in | Negative | Cabin C exists | G, D11–D8 | **400**, `fields` names `checkOut` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-057 | Phone over 20 digits | Negative | Cabin C exists | G, phone of 30 digits (7–20 allowed) | **400**, `fields` names `phone` | `rejectsAnInvalidBooking` (data-driven) |
| TC-API-058 | Exactly as many guests as the cabin sleeps | Edge | C sleeps 4 | G, guests `4` | **201**, `Location` to the booking, `guests` `4` | `acceptsAValueAtTheLimit` (data-driven) |
| TC-API-059 | Guest name of exactly 100 characters | Edge | Cabin C exists | G, guestName 100 × `A` (maximum 100) | **201**, `Location` to the booking, the name as sent | `acceptsAValueAtTheLimit` (data-driven) |
| TC-API-060 | Empty phone | Negative | Cabin C exists | G, phone `""` | **400**, `fields` names `phone` | `rejectsAnInvalidBooking` (data-driven) |

### Retry safety: `RetrySafetyApiTest` (REQ-RTY)

All rows: POST `/api/cabins/{cabinId}/bookings`.

| ID | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- |
| **TC-API-038** | **Repeat a create with the same key** | Edge | Cabin C, no bookings | G, D8–D11, key K, sent twice | Both **201** with the same `Location` and body; only the second has `Idempotent-Replayed: true`; C has **exactly one** booking; its history has one `CREATED` | `aRepeatedCreateReturnsTheSameBookingAndCreatesNoDuplicate` |
| TC-API-039 | Ten copies sent at the same moment | Edge | Cabin C, no bookings | G, D8–D11, key K, 10 parallel requests | All **201** with the same booking id; exactly one answer is not a replay; C has one booking | `concurrentCopiesMakeOneBooking` |
| TC-API-040 | Same key, different body | Negative | Booking made with key K | G, D20–D22, key K | **422**, message names `Idempotency-Key`; C still has one booking | `theSameKeyWithADifferentBodyIsRefused` |
| TC-API-041 | Same key after a refused attempt | Edge | Cabin C, no bookings | G with guests 5 and key K (refused **400**), then guests 2 with key K | **201**, not a replay; C has one booking | `aRefusalDoesNotUseUpTheKey` |

### Overlapping dates: `OverlapApiTest` (REQ-OVL)

All rows: POST `/api/cabins/{cabinId}/bookings`. Precondition for every row: C is booked D8–D11.

| ID | Test scenario | Type | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- |
| **TC-API-042** | **Book nights already taken** | Negative | G with a new key, four stays: D8–D11 (same), D10–D13 (starts inside), D6–D9 (ends inside), D7–D12 (covers it) | Each **409**, error shape, message names the cabin; C still has **only** the first booking | `anOverlappingStayIsRejectedWith409` |
| TC-API-043 | Start on the day the other leaves | Edge | G, D11–D13 | **201**; C has 2 bookings | `aStayStartingOnTheCheckOutDayIsBooked` |
| TC-API-044 | End on the day the other arrives | Edge | G, D5–D8 | **201**; C has 2 bookings | `aStayEndingOnTheCheckInDayIsBooked` |

### History: `BookingHistoryApiTest` (REQ-HIS)

| ID | Endpoint | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- | --- |
| TC-API-045 | GET `/api/bookings/{id}/history` | History of a booking | Positive | Guest booking D8–D11, changed to D8–D12 at the front desk, then cancelled | id of the booking | **200**, events `CREATED`, `CHANGED`, `CANCELLED` in order, each with a time; still readable after cancelling | `recordsEachChangeInOrder` |
| TC-API-046 | GET `/api/bookings/{id}/history` | Unknown booking | Negative | none | id `999999999` | **404**, "Booking 999999999 not found" | `unknownBookingIsNotFound` |
| TC-API-047 | GET `/api/bookings/{id}/history` | Id that is not a number | Negative | none | id `abc` | **400**, `fields` names `id` | `rejectsAnIdThatIsNotANumber` |

### Availability: `AvailabilityApiTest` (REQ-AVL)

All rows: GET `/api/availability`.

| ID | Test scenario | Type | Precondition | Request data | Expected result | Test method |
| --- | --- | --- | --- | --- | --- | --- |
| TC-API-048 | A free cabin is listed | Positive | Cabin C, free | D8–D11, guests 2 | **200**, C listed with sleeps 4 and `price.total` `3000.00` | `listsAFreeCabinWithItsPrice` |
| TC-API-049 | A booked cabin is left out | Positive | C booked D9–D10 | D8–D11, guests 2 | **200**, C not listed | `leavesOutABookedCabin` |
| TC-API-050 | A cabin too small is left out | Edge | C sleeps 4 | D8–D11, guests 5 | **200**, C not listed; every cabin listed sleeps at least 5 | `leavesOutACabinTooSmall` |
| TC-API-051 | No dates | Negative | none | no query | **400**, `fields` names `checkIn`, `checkOut` | `requiresDates` |
| TC-API-052 | Check-out before check-in | Negative | none | D11–D8, guests 2 | **400**, `fields` names `checkOut` | `rejectsCheckOutBeforeCheckIn` |

**Totals:** 60 test cases: 16 positive, 29 negative, 15 edge. REQ-CON is checked in every one.

### The two key test cases, written out

**TC-API-038: a repeated create never makes a duplicate booking**

| Field | Value |
| --- | --- |
| Requirement | REQ-RTY: repeating a create with the same `Idempotency-Key` never creates a second booking |
| Type | Edge |
| Automated test | `RetrySafetyApiTest.aRepeatedCreateReturnsTheSameBookingAndCreatesNoDuplicate` |
| Preconditions | API running; cabin C created by the test, with no bookings |
| Steps | 1. POST G (D8–D11) to `/api/cabins/{C}/bookings` with key K. 2. Send the identical request again with key K. 3. GET `/api/bookings?cabinId={C}`. 4. GET `/api/bookings/{id}/history` |
| Expected result | Both POSTs **201** with the same `Location` and the same body. Only the second carries `Idempotent-Replayed: true`. Step 3 lists exactly one booking. Step 4 has exactly one `CREATED` event |
| Actual result / status | Recorded in the Allure report each run: Pass or Fail |

**TC-API-042: an overlapping booking is rejected**

| Field | Value |
| --- | --- |
| Requirement | REQ-OVL: a guest booking that overlaps an existing one is refused with `409` |
| Type | Negative |
| Automated test | `OverlapApiTest.anOverlappingStayIsRejectedWith409` |
| Preconditions | API running; cabin C created by the test and booked D8–D11 |
| Steps | 1. POST G to `/api/cabins/{C}/bookings` with a new key for each of: D8–D11, D10–D13, D6–D9, D7–D12. 2. GET `/api/bookings?cabinId={C}` |
| Expected result | Each POST **409** with the error shape and a message naming the cabin. Step 2 lists only the original booking |
| Actual result / status | Recorded in the Allure report each run: Pass or Fail |

## 7. Environment and tools

| Tool | Version | Used for |
| --- | --- | --- |
| Postman | n/a | Exploring the API by hand and sanity-checking each endpoint: `postman/kakum-lodge.postman_collection.json` |
| Java (Temurin) | 21 | Runs the suite |
| Maven | 3.9 | Builds and runs the suite; every dependency version pinned in `pom.xml` |
| REST Assured | 7.0.1 | Sends the requests and reads the responses |
| JUnit (Jupiter) | 6.1.3 | Runs the tests |
| AssertJ | 3.27.7 | Readable assertions |
| networknt json-schema-validator | 3.0.9 | Checks bodies against the OpenAPI schemas |
| Allure | 3.2.0 (report 2.46.2) | The report the manager reads after each run |
| Docker + Docker Compose | n/a | Starts the API and runs the suite in containers |
| GitHub Actions | n/a | Runs everything on every push and publishes the report |

**Environments:**

- **Local:** an API you started yourself on `http://localhost:8080`.
- **Pipeline:** Docker Compose builds the API from commit `e4af5b4`, waits until it answers, then
  runs the suite in a second container against `http://api:8080`.

The base URL comes from `-Dapi.baseUrl`, else the `API_BASE_URL` environment variable, else
`api.baseUrl` in `src/test/resources/config/dev.properties` (`http://localhost:8080`). It is
never written into the code. Another environment needs only its own `config/<env>.properties`,
run with `-Denv=<env>`.

## 8. How to run

Locally, against an API already running on port 8080:

```bash
mvn test -Dapi.baseUrl=http://localhost:8080
mvn allure:report        # report in target/allure-report/index.html
```

Everything in Docker, as the pipeline does:

```bash
docker compose up --build --abort-on-container-exit --exit-code-from tests
```

In GitHub Actions this runs on every push and pull request. A failing test fails the build. The
Allure report and raw results are published as artifacts on every run, pass or fail.

## 9. Entry and exit criteria

**Entry:** the API at the pinned commit builds and answers on its port; the contract copy matches
that commit.

**Exit:** all 60 test cases pass; every contract status is exercised; the Allure report is
published; any failure is logged as a defect with its TC-ID, the request and the response
(all three are in the Allure report).

## 10. Deliverables

| Deliverable | Where |
| --- | --- |
| This test plan | `TESTPLAN.md` |
| Automated suite | `src/test/java/com/kakum/lodge/apitests/` |
| Postman collection | `postman/` |
| Dockerfile and pipeline | `Dockerfile`, `docker/`, `docker-compose.yml`, `.github/workflows/api-tests.yml` |
| Allure report | Each pipeline run's `allure-report` artifact; a sample in `docs/sample-report/` |
| Results and rationale | `docs/test-results.md` |

## 11. Risks

| Risk | How it is handled |
| --- | --- |
| Data builds up: no reset endpoint | Each test makes its own cabin; no test assumes a list is short; the pipeline starts a fresh API each run |
| Dates go stale | All dates are relative to the run date |
| The API's own spec drifts from what was agreed | The contract is a pinned copy, not fetched from the running API |
| New response fields (seasonal pricing) | Schemas allow extra properties; no test compares a whole payload |
| Retry races only show under load | TC-API-039 sends ten copies at the same moment |
