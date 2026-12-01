# syntax=docker/dockerfile:1.7
ARG SERVICE_MODULE

FROM maven:3.9.16-eclipse-temurin-17-alpine AS build
ARG SERVICE_MODULE
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -pl "${SERVICE_MODULE}" -am -DskipTests package && \
    test -f "${SERVICE_MODULE}/target/${SERVICE_MODULE}-0.1.0-SNAPSHOT.jar"

FROM eclipse-temurin:17-jre-jammy AS runtime
ARG SERVICE_MODULE
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system spring \
    && useradd --system --gid spring --home-dir /app --shell /usr/sbin/nologin spring
WORKDIR /app
COPY --from=build --chown=spring:spring "/workspace/${SERVICE_MODULE}/target/${SERVICE_MODULE}-0.1.0-SNAPSHOT.jar" /app/app.jar
USER spring:spring
ENV SERVER_PORT=8080
ENV MANAGEMENT_SERVER_PORT=9180
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+UseContainerSupport", "-jar", "/app/app.jar"]
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s --retries=5 \
    CMD curl -fsS "http://127.0.0.1:${MANAGEMENT_SERVER_PORT}/actuator/health" || exit 1
