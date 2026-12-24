# Test results and rationale

What the suite found when run against the Kakum Lodge API, and why it is built the way it is.
The plan it follows is [TESTPLAN.md](../TESTPLAN.md).

## The run behind the sample report

| | |
| --- | --- |
| Date | 24 December 2026 |
| API | `spring-web-c-kakum-lodge` at `e4af5b4`, built from that commit and started locally |
| Command | `mvn clean verify -Dapi.baseUrl=...`, then `mvn allure:report` |
| Result | **60 tests, 60 passed**, 0 failed, 0 broken, 0 skipped, on a fresh API |
| Report | [sample-report/index.html](sample-report/index.html) |

| Test class | Tests | Passed |
| --- | --- | --- |
| `CabinsApiTest` | 10 | 10 |
| `FrontDeskBookingsApiTest` | 14 | 14 |
| `GuestBookingApiTest` | 21 | 21 |
| `RetrySafetyApiTest` | 4 | 4 |
| `OverlapApiTest` | 3 | 3 |
| `BookingHistoryApiTest` | 3 | 3 |
| `AvailabilityApiTest` | 5 | 5 |

## Coverage of the contract

Every status the contract documents, for all 13 operations, was returned by at least one test
in this run: 31 of 31. No test got a status the contract does not list. These figures come from
the HTTP exchanges Allure recorded, not from reading the tests.

| Method | Path | Statuses exercised |
| --- | --- | --- |
| GET | `/api/cabins` | 200 |
| GET | `/api/cabins/{id}` | 200, 404 |
| POST | `/api/cabins` | 201, 400 |
| PUT | `/api/cabins/{id}` | 200, 400, 404 |
| DELETE | `/api/cabins/{id}` | 204, 404 |
| GET | `/api/bookings` | 200 |
| GET | `/api/bookings/{id}` | 200, 404 |
| POST | `/api/bookings` | 201, 400, 404 |
| PUT | `/api/bookings/{id}` | 200, 400, 404 |
| DELETE | `/api/bookings/{id}` | 204, 404 |
| POST | `/api/cabins/{cabinId}/bookings` | 201, 400, 404, 409, 422 |
| GET | `/api/bookings/{id}/history` | 200, 400, 404 |
| GET | `/api/availability` | 200, 400 |

## The two tests the brief asks for

- **Retry safety:** `RetrySafetyApiTest.aRepeatedCreateReturnsTheSameBookingAndCreatesNoDuplicate`
  passed. The retry got the same `201`, the same `Location` and the same body, with
  `Idempotent-Replayed: true`; the cabin had one booking, whose history had one `CREATED` event.
  `concurrentCopiesMakeOneBooking` also passed: ten copies sent at once made one booking, and
  exactly one answer was not a replay.
- **Overlap:** `OverlapApiTest.anOverlappingStayIsRejectedWith409` passed. All four kinds of
  overlap got `409`, with a message naming the cabin, and the cabin kept its one booking.
  Back-to-back stays were booked.

## Observations

These are not failures: the contract says nothing either way. They are worth a decision.

- **Deleting a cabin leaves its bookings behind.** `DELETE /api/cabins/{id}` answers `204` even
  when the cabin has bookings. The bookings stay, still pointing at the deleted cabin: they can
  be read, but a `PUT` on one answers `404 Cabin {id} not found`, so the front desk can no longer
  change them. This is the front desk's original behaviour, unchanged by the guest booking
  feature.
- **The front desk can still double-book.** `POST /api/bookings` accepts dates that overlap an
  existing booking (`stillAcceptsAnOverlap`). This is deliberate: its contract did not change.
  Only the guest's endpoint refuses overlaps.
- **Test data builds up.** The API keeps everything in memory and has no reset. Each run creates
  52 cabins and deletes one, so 51 stay, with their bookings. They show up in `GET /api/cabins`
  and in availability searches. The tests never assume a list is short, and the pipeline starts
  a fresh API each run.
- **What the second run taught.** The Postman collection passed on a fresh run but failed on the
  second run in the Postman app: "Book the test cabin" answered `422` instead of `201`. The app
  keeps collection variables between runs, and the collection made an `Idempotency-Key` only when
  none was set, so run 2 booked a new cabin with run 1's key. The API was right to refuse it; the
  test data was stale. The collection now makes a new key each run, when it creates its cabin.
  The REST Assured suite never had this problem: every test creates its own cabin and its own
  key, and dates are relative to the run date, so it passes on any server state, run after run.

- **The pipeline fails the build when a test fails.** To prove it, `CabinsApiTest.createsACabin`
  was broken on purpose on the branch `prove-pipeline-gates` (expecting `200` instead of `201`).
  The run went red, and the Allure report and raw results were still published, showing the
  failure: [red run 51554688204](https://github.com/suraj-mohammed-amalitech/kakum-lodge-api-tests/actions/runs/51554688204).
  `main` was never changed and stays green.

  
## Why it is built this way

- **The contract is a copy, not fetched from the running API.** The tests check what was agreed
  at `e4af5b4`. If the API changed its own spec, a fetched copy would agree with it and pass.
- **Bodies are checked against the schema, never compared whole.** Seasonal pricing may add
  fields. The schemas allow extra properties, so a new field fails nothing, while a missing or
  wrongly typed one does. Each test also checks the values its scenario is about.
- **No test asserts a field is absent unless the contract forbids it.** TC-API-013 once asserted
  that a front-desk booking has no `price`. The contract lists `price` as optional on every
  booking, and seasonal pricing is likely to add it, so that check would have failed a test about
  reading a booking. It was removed.
- **Each test makes its own cabin.** With no reset endpoint, sharing a cabin would make tests
  depend on each other's dates and on the order they run in. No test relies on seeded data.
- **Dates are relative to the day the tests run.** Stays start a year ahead, so they never fall
  into the past, and a stay still reads plainly in the code: `day(8)` to `day(11)` is three
  nights. A past date is used only to test that it is refused.
- **Amounts are read exactly.** Prices are compared as `BigDecimal` from the response text, so
  `3000.00` is never rounded through a `double`.
- **The pipeline builds the API from its pinned commit.** The API repo is not changed and has no
  image to pull. Building it from `e4af5b4` means every run tests the same code, and a new API
  version is tested only when the pin is moved on purpose.
- **Allure 2, as one HTML file.** Allure 2's generator runs on the JDK, so the pipeline needs no
  Node. A single self-contained file opens straight from a downloaded artifact. A multi-file
  report needs a web server.

