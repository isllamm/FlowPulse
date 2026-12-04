# syntax=docker/dockerfile:1
# Multi-stage portable image for the stateless FlowPulse push relay (Fly.io, Cloud Run, self-hosted).
# Build from repository root: docker build -f server/Dockerfile -t flowpulse-relay .

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY build-logic ./build-logic
COPY server ./server
# Provide minimal stub settings so only :server is built cleanly in the container.
RUN printf 'rootProject.name = "FlowPulse"\ninclude(":server")\n' > settings.gradle.kts \
 && ./gradlew :server:installDist --no-daemon

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S relay && adduser -S relay -G relay
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
USER relay
ENV PORT=8080 HOST=0.0.0.0
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:${PORT}/healthz || exit 1
ENTRYPOINT ["/app/bin/server"]
