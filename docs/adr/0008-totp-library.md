# ADR 0008 — TOTP library

SEC-07 requires RFC 6238 for Owner accounts. The server uses `dev.samstevens.totp:totp` 1.7.1 (Maven Central, checked 2026-12-12). It generates a Base32 secret, builds the `otpauth` URI, and checks a 6-digit code with a one-step window. The app clock is passed in, so tests do not depend on a hidden system clock inside the library.

The secret is encrypted with AES-GCM before it is stored in `users.totp_secret_enc`. The key is `TOTP_ENCRYPTION_KEY` (at least 32 bytes). Dev and test have a local default. The prod profile has no default. Recovery codes are stored only as SHA-256 hashes in `recovery_codes` (V5). They are returned once, on enable.
