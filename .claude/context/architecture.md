# Architecture

## Now

Layered Gradle modules: `tw-core` (domain, including the order aggregate and its state machines) ← `tw-workflow` (use cases, services, ports) and `tw-persistence-api` (JPA). Every port has a persistence adapter on SQLite. Orders are written through the aggregate (`OrderRepository`) and read for the board and the card through flat views (`OrderQueries`, CQRS-lite); `OrdersChanged` after the commit tells screens to read again. Applications are wired with Spring Boot auto-configuration (`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`).

## Direction (see ADR statuses)

- **Build-time plugins** (ADR 0004, accepted as the target; MVP keeps five modules and follows `.claude/rules/architecture.md`): plain-Java `tw-api` with ports, events and extension points; `tw-kernel` with use cases and the event bus; adapters, shells and plugins depend only on `tw-api`; desktop and web are different assemblies.
- **Two state machines** (ADR 0005, accepted): order and work item; `RepairTask` disappears; vehicle-specific code stays behind the `vehicle` package boundary.
- **Embedded database** (ADR 0009, accepted): SQLite in WAL mode, Flyway, portable SQL, money as minor units, UUIDs as text, `VACUUM INTO` backups.
- **Tablets over Wi-Fi** (ADR 0006): the desktop app embeds a LAN server (REST + WebSocket + mobile web UI); devices pair by QR code.

## Where to look

- Diagrams: `../../tw-docs/diagrams` (C4 levels 1–3, sequences, state machines, module graphs).
- Rationale: `../../tw-docs/notes/2026-11-15-extension-architecture.md`, `tw-docs/notes/2026-11-15-product-rethink.md`.
