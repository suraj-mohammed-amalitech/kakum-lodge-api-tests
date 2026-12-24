# Kakum Lodge API tests

Automated black-box tests for the Kakum Lodge booking API. They call the running API over HTTP
and check every response against its OpenAPI contract. The API's own code is never changed.

- **What is tested and why:** [docs/test-strategy.md](docs/test-strategy.md), written before the
  tests.
- **What a run found:** [docs/test-results.md](docs/test-results.md).
- **A sample report:** [docs/sample-report/index.html](docs/sample-report/index.html). Download
  it and open it in a browser; it is one self-contained file.

The API under test is
[spring-web-c-kakum-lodge](https://github.com/suraj-mohammed-amalitech/spring-web-c-kakum-lodge)
at commit `e4af5b4`.

## Run everything in Docker

Needs Docker with Compose. This builds the API from its pinned commit, waits until it answers,
then runs the suite against it:

```bash
docker compose up --build --abort-on-container-exit --exit-code-from tests
docker compose cp tests:/tests/target/. target/
docker compose down
```

The command exits with the tests' status. The report is then in
`target/allure-report/index.html`.

## Run against an API you started yourself

Needs JDK 21 and Maven 3.9 or later. Start the API (from its repo: `mvn spring-boot:run`), then:

```bash
mvn test -Dapi.baseUrl=http://localhost:8080
```

The base URL comes from `-Dapi.baseUrl`, else the `API_BASE_URL` environment variable, else
`api.baseUrl` in [src/test/resources/config/dev.properties](src/test/resources/config/dev.properties)
(`http://localhost:8080`). Another environment needs only its own `config/<env>.properties`, run
with `-Denv=<env>`.

Then build the report:

```bash
ALLURE_NO_ANALYTICS=true mvn allure:report
```

The first time, Maven downloads the Allure 2 report generator into `target/`. Setting
`ALLURE_NO_ANALYTICS=true` leaves Allure's Google Analytics tag out of the report.

## In the pipeline

[.github/workflows/api-tests.yml](.github/workflows/api-tests.yml) runs on every push and pull
request. It runs the Docker Compose command above, so a failing test fails the build. Pass or
fail, it then publishes two artifacts: `allure-report`, the report, and `test-results`, the raw
Allure and Surefire results. The job summary shows the totals.

## Postman

[postman/kakum-lodge.postman_collection.json](postman/kakum-lodge.postman_collection.json) has a
request for each scenario worth trying by hand, with a test on each. Import it with
[postman/local.postman_environment.json](postman/local.postman_environment.json), whose
`baseUrl` is `http://localhost:8080`, then run the folders in order.

## Layout

| Path | What it holds |
| --- | --- |
| `src/test/java/.../cabins` | `CabinsApiTest`: the front desk's cabins |
| `src/test/java/.../bookings` | `FrontDeskBookingsApiTest` and `BookingHistoryApiTest` |
| `src/test/java/.../guest` | `GuestBookingApiTest`, `RetrySafetyApiTest` and `OverlapApiTest`: book a cabin |
| `src/test/java/.../search` | `AvailabilityApiTest` |
| `src/test/java/.../support` | The base URL, the contract check, the error-shape check and test data |
| `src/test/resources/openapi.json` | The API's contract, copied from the commit under test |
| `docker/` | The API's Dockerfile, and the script the test container runs |

Every version is pinned in `pom.xml`, the Dockerfiles and the workflow. The Maven enforcer
fails the build if a plugin's version is left out.
