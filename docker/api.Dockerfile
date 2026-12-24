# syntax=docker/dockerfile:1
# The API under test, built from its repository at a pinned commit. Its code is not changed.
ARG LODGE_REPO=https://github.com/suraj-mohammed-amalitech/spring-web-c-kakum-lodge.git
ARG LODGE_COMMIT=e4af5b49196499242e02f5c8dad4aceea842b88b

FROM maven:3.9.16-eclipse-temurin-21 AS build
ARG LODGE_REPO
ARG LODGE_COMMIT
ADD ${LODGE_REPO}#${LODGE_COMMIT} /src
WORKDIR /src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21.0.13.1_2-jre
RUN useradd --system --no-create-home api
COPY --from=build /src/target/cabins-api-1.0.0.jar /app/api.jar
USER api
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/api.jar"]
