# Builds one runtime image shared by all six CivicVote microservices.
# Which service a container runs is selected at `docker run`/compose time via
# the MAIN_CLASS and SPRING_PROFILES_ACTIVE environment variables.

FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B clean compile dependency:copy-dependencies -DoutputDirectory=target/dependency -DskipTests

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/classes ./classes
COPY --from=build /build/target/dependency ./dependency

ENV MAIN_CLASS=com.civicvote.eureka.EurekaServerApplication
ENV SPRING_PROFILES_ACTIVE=eureka

ENTRYPOINT ["sh", "-c", "exec java -cp classes:dependency/* \"$MAIN_CLASS\" --spring.profiles.active=\"$SPRING_PROFILES_ACTIVE\""]
