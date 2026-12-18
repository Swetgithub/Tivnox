# Build from tivnox-server/: docker build -t tivnox-server .
# TLS ends at the proxy. The prod profile requires TLS unless
# TIVNOX_SECURITY_REQUIRE_TLS=false. The health check calls HTTP on localhost,
# so a plain HTTP stack must leave that override off.
# Base images publish linux/amd64 and linux/arm64. Digests are not pinned.
# TODO(VERIFY): pin eclipse-temurin digests before a published release.
# This image was not built on the authoring PC: Docker is not installed there.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home tivnox
USER tivnox
WORKDIR /app
COPY --from=build --chown=tivnox:tivnox /src/build/libs/tivnox-server-*.jar /app/app.jar
ENV SPRING_PROFILES_ACTIVE=prod \
    TIVNOX_POSTGRES_EMBEDDED=false \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=8 \
    CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
