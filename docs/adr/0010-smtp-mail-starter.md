# ADR 0010 — SMTP through Spring Mail

FR-C23 requires an `EmailSender` port and an SMTP adapter. The JDK has no maintained SMTP client. `spring-boot-starter-mail` is the Spring Boot 3.5 mail starter already aligned with the Boot version in this repo. It is used only by the SMTP adapter. When `SMTP_HOST` is empty, the log adapter writes the message and does not open a network connection. No SMS library is added.
