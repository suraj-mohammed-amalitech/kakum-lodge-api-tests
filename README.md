# Kakum Lodge API tests

Automated black-box tests for the Kakum Lodge booking API. They call the running API over HTTP
and check every response against its OpenAPI contract. The API's own code is never changed.

## Run against a running API

Needs JDK 21 and Maven 3.9 or later.

```bash
mvn test -Dapi.baseUrl=http://localhost:8080
```
