# syntax=docker/dockerfile:1
# The test runner: runs the suite against API_BASE_URL, then builds the Allure report.
FROM maven:3.9.16-eclipse-temurin-21

WORKDIR /tests

# Dependencies and the Allure report generator first, so they stay cached between builds.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline allure:install

COPY src ./src
COPY docker/run-tests.sh /usr/local/bin/run-tests
RUN chmod +x /usr/local/bin/run-tests

ENV API_BASE_URL=http://api:8080 \
    ALLURE_NO_ANALYTICS=true

ENTRYPOINT ["run-tests"]
