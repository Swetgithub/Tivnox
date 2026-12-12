# Build from tivnox-server/: docker build -t tivnox-server .
# TLS ends at the host. Do not set tivnox.security.require-tls inside this
# container: the health check calls HTTP on localhost and would fail.
# TODO(VERIFY): pin a digest for eclipse-temurin:21-jre before publishing an image.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home tivnox
USER tivnox
WORKDIR /app
COPY --from=build /src/build/libs/tivnox-server-*.jar /app/app.jar
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=5 CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
