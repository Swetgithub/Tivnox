# ADR 0003 — Bouncy Castle for Argon2id

Section 5.1 requires Argon2id through Spring Security's `Argon2PasswordEncoder`. That class calls Bouncy Castle and does not pull it in by itself. `org.bouncycastle:bcprov-jdk18on` 1.87 (Maven Central, 2026-11-11) is added so the encoder can run. The Spring Boot BOM does not manage it. No other Bouncy Castle APIs are used.
