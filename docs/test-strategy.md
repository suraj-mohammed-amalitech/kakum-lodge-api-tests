# API test strategy: Kakum Lodge booking API

Written before the tests, so another QA engineer can run the same checks without asking.

## What is under test

The Kakum Lodge booking API from the Spring Web Fundamentals lab, at commit `e4af5b4` of
`github.com/suraj-mohammed-amalitech/spring-web-c-kakum-lodge`. It is tested from the outside,
over HTTP only. Its code is never changed to make a test pass.

The contract is the API's own OpenAPI spec (`docs/openapi.json` at that commit). A copy is kept
in this repo at `src/test/resources/openapi.json`, so the tests check against the contract that
was agreed, not whatever the running API happens to describe.

## Endpoints in scope

| Method | Path | Owner | Statuses in the contract |
| --- | --- | --- | --- |
| GET | `/api/cabins` | Front desk | 200 |
| GET | `/api/cabins/{id}` | Front desk | 200, 404 |
| POST | `/api/cabins` | Front desk | 201, 400 |
| PUT | `/api/cabins/{id}` | Front desk | 200, 400, 404 |
| DELETE | `/api/cabins/{id}` | Front desk | 204, 404 |
| GET | `/api/bookings` (optional `?cabinId=`) | Front desk | 200 |
| GET | `/api/bookings/{id}` | Front desk | 200, 404 |
| POST | `/api/bookings` | Front desk | 201, 400, 404 |
| PUT | `/api/bookings/{id}` | Front desk | 200, 400, 404 |
| DELETE | `/api/bookings/{id}` | Front desk | 204, 404 |
| POST | `/api/cabins/{cabinId}/bookings` | Guest | 201, 400, 404, 409, 422 |
| GET | `/api/bookings/{id}/history` | Guest and front desk | 200, 400, 404 |
| GET | `/api/availability` | Guest | 200, 400 |

All 13 operations in the spec are covered: GET, POST, PUT and DELETE.

## Tools

| Tool | Used for |
| --- | --- |
| Postman | Exploring the API by hand and sanity-checking each endpoint: `postman/kakum-lodge.postman_collection.json` |
| REST Assured 7 + JUnit 6 (Jupiter) | The automated suite that runs in the pipeline |
| AssertJ | Readable assertions on lists and values |
| networknt json-schema-validator | Checks every response body against the schema the OpenAPI spec gives for that operation and status |
| Allure | The report the manager reads after each run |
| Docker + docker compose | Starts the API and runs the suite against it in containers |
| GitHub Actions | Runs everything on every push, and publishes the report and results |

## How every response is checked

Each test asserts four things, not only the status code:

1. **Status code**, and that the status is one the contract lists for that operation. A status
   the spec does not document fails the test.
2. **Headers**: `Content-Type: application/json` on every body; `Location` on every `201`,
   pointing at the new resource; `Idempotent-Replayed: true` only on a replayed guest booking.
3. **Body against the contract**: the body is validated against the schema the spec gives for
   that operation and status (`OpenApiContract.assertMatches`). This catches wrong types,
   wrong shapes and wrong error bodies.
4. **The values that matter**: the fields the scenario is about, such as the booking's dates,
   its price, or which field an error names.

Tests never compare the whole raw payload. Seasonal pricing may add fields to responses; the
schemas allow extra properties, so a new field fails nothing that is not about it.

Every error is checked for the shared error shape: `timestamp`, `status`, `error`, `message` and
`fields`, with `fields` naming each input at fault for a `400`.

## Test data

The API keeps its data in memory and has no reset endpoint. So that tests do not depend on each
other or on the order they run in:

- **Each test that books creates its own cabin first** (`POST /api/cabins`). No two tests book
  the same cabin, so their dates can never collide.
- **Each guest booking uses a new `Idempotency-Key`** (a random UUID), unless reusing one is the
  point of the test.
- **No test relies on the seeded cabins or bookings.** Even the read-only tests use a cabin they
  made, so the suite passes whatever data the API starts with.
- **Dates are relative to the day the tests run.** Every stay starts a year or more ahead
  (`TestData.day(n)`), so it is always in the future and the tests never go stale.
  A test cabin's nightly rate is `1000.00`, so three nights cost `3000.00`.

## Scenarios

### Cabins (`CabinsApiTest`)

| Scenario | Expected |
| --- | --- |
| List cabins | `200`, a list including a cabin the test just created |
| Get a cabin | `200`, its id, name, sleeps and nightly rate |
| Get an unknown cabin | `404`, error shape, message "Cabin {id} not found" |
| Create a cabin | `201`, `Location` ending `/api/cabins/{id}`, and a `GET` there returns it |
| Create with a blank name, `sleeps` 0 and no rate | `400`, `fields` names `name`, `sleeps` and `nightlyRate` |
| Change a cabin | `200` with the new values, and a `GET` shows them |
| Change an unknown cabin / with invalid values | `404` / `400` with `fields` |
| Delete a cabin | `204` with no body, then `GET` gives `404` |
| Delete an unknown cabin | `404` |

### Front-desk bookings (`FrontDeskBookingsApiTest`)

| Scenario | Expected |
| --- | --- |
| List all bookings | `200`, a list of bookings matching the contract |
| List one cabin's bookings | `200`, only that cabin's bookings |
| Get a booking | `200`, all seven fields, and no `price` (the front desk agrees none) |
| Get an unknown booking | `404`, error shape |
| Make a booking | `201`, `Location` ending `/api/bookings/{id}` |
| Book an unknown cabin | `404` |
| Check-out not after check-in | `400` |
| Missing fields, `guests` 0 | `400`, `fields` names `checkIn` and `guests` |
| Change a booking / an unknown one / with invalid values | `200` / `404` / `400` |
| Cancel a booking, then fetch it | `204`, then `404` |
| Cancel an unknown booking | `404` |
| Book dates that overlap an existing booking | `201`: the front desk may still double-book; its contract did not change |

### Guest booking: book a cabin (`GuestBookingApiTest`)

| Scenario | Expected |
| --- | --- |
| Book a free cabin | `201`, `Location` ending `/api/bookings/{id}`, no `Idempotent-Replayed` header, the booking's fields, and `price.total` `3000.00` for three nights |
| Fetch the `Location` | `200`, the same booking with its price |
| Unknown cabin | `404`, message "Cabin {id} not found" |
| No `Idempotency-Key` | `400`, `fields` names `Idempotency-Key` |
| A key shorter than 16 characters | `400`, `fields` names `Idempotency-Key` |
| Check-out on or before check-in | `400`, `fields` names `checkOut` |
| Check-in in the past | `400`, `fields` names `checkIn` |
| More guests than the cabin sleeps | `400`, `fields` names `guests` |
| Missing fields | `400`, `fields` names each one |
| A body that is not JSON | `400`, error shape |
| A cabin id that is not a number | `400`, `fields` names `cabinId` |
| A phone with letters, or a guest name over 100 characters | `400`, `fields` names it |

### Retry safety (`RetrySafetyApiTest`)

**The test that proves a create is safe under retry is
`RetrySafetyApiTest.aRepeatedCreateReturnsTheSameBookingAndCreatesNoDuplicate`.** It sends the
same request with the same key twice and checks:

- both answers are `201` with the same `Location` and the same booking;
- the second carries `Idempotent-Replayed: true` and the first does not;
- the cabin has exactly one booking afterwards (`GET /api/bookings?cabinId=`);
- the booking's history has exactly one `CREATED` event.

| Other retry scenarios | Expected |
| --- | --- |
| Ten copies of one request sent at the same moment | All `201` with the same booking id; exactly one booking |
| The same key with a different body | `422`, error shape; still one booking |
| The same key after a refused (`400`) attempt | The corrected request is booked (`201`): a refusal does not use up the key |

### Overlapping dates (`OverlapApiTest`)

**The test that proves an overlapping booking is rejected is
`OverlapApiTest.anOverlappingStayIsRejectedWith409`.** It books a cabin from `day(8)` to
`day(11)` (three nights, a year from the run date), then tries each kind of overlap with a new
key: the same dates, starting inside, ending inside, and covering the whole stay. Each gets `409` with the error shape and a message naming the cabin,
and the cabin still has exactly one booking.

| Other overlap scenarios | Expected |
| --- | --- |
| A stay starting on the day the other leaves | `201`: back-to-back stays are allowed |
| A stay ending on the day the other arrives | `201` |

### History (`BookingHistoryApiTest`)

| Scenario | Expected |
| --- | --- |
| Book, change at the front desk, cancel | `200`, events `CREATED`, `CHANGED`, `CANCELLED` in order, still readable after the cancellation |
| Unknown booking | `404` |
| Id that is not a number | `400`, `fields` names `id` |

### Availability (`AvailabilityApiTest`)

| Scenario | Expected |
| --- | --- |
| A free cabin | Listed, with the price of the stay |
| A cabin booked for those nights | Not listed |
| A cabin too small for the party | Not listed |
| No dates | `400`, `fields` names `checkIn` and `checkOut` |
| Check-out before check-in | `400`, `fields` names `checkOut` |

## How to run

Locally, against an API already running on port 8080:

```bash
mvn test -Dapi.baseUrl=http://localhost:8080
```

In the pipeline, `docker compose` builds the API from its pinned commit, waits until it answers,
then runs the suite in a second container. A failing test fails the build. The Allure report and
the raw results are published as artifacts on every run, pass or fail.

## Out of scope

- **Load and performance.** No test measures response times or behaviour under load.
- **Security.** The API has no logins, so there is nothing to test for authentication.
- **Restarts.** Data is in memory; what happens across a restart is not tested.
- **The API's unit tests.** They live in the API's repo; this suite only tests from outside.
