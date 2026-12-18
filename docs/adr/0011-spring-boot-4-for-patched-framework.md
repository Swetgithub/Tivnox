# ADR 0011 — Spring Boot 4.2.1 for a patched Spring Framework

Section 5.1 named Spring Boot 3.x. The last open-source 3.5 release on Maven Central is 3.5.16, and it resolves `spring-webmvc` 6.2.19. Maven Central has no 6.2.20 or later. The SSE stream-corruption advisory that failed the image scan lists 6.2.0–6.2.19 as affected. The open-source fix starts at Framework 7.0.9.

Spring Boot 4.2.1 resolves `spring-webmvc` 7.1.1 and runs on Java 21. JSON stays on Jackson 2 through the deprecated `spring-boot-jackson2` module and `spring.http.converters.preferred-json-mapper=jackson2`, so request and response bodies keep the Boot 3.5 mapper. Modulith moves to 2.2.0. The scheduler uses `db-scheduler-spring-boot-4-starter` 17.3.0. CI Testcontainers moves to the 2.0 artifact names managed by Boot 4.2.1.
