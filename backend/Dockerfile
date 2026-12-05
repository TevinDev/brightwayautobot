# Brightway backend image (used by Railway and by docker-compose).
# NOT yet built on the development machine (no Docker there): do a first build on Railway or any machine with Docker.

# ---- build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Dependencies first, so this layer is cached until pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
# Tests need a database, so they are run in CI or locally, not while building the image.
RUN mvn -B -q package -DskipTests

# ---- run ----
FROM eclipse-temurin:21-jre
# Logo and image rendering (Batik, Java 2D) needs a font library and at least one font on a headless server.
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 --create-home app \
    && mkdir -p /data/storage \
    && chown -R app /data
WORKDIR /app
COPY --from=build /build/target/brightway-platform-*.jar /app/app.jar
USER app
# Production profile: ProductionGuard refuses to start while any development default is still in place.
ENV SPRING_PROFILES_ACTIVE=prod \
    BRIGHTWAY_STORAGE_ROOT=/data/storage \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Djava.awt.headless=true"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
