# 0009. Use SQLite as the embedded database

- **Status:** Accepted
- **Date:** 2026-11-22
- **Deciders:** project owner
- **Amended:** 2026-12-07 by the owner, while implementing #45: app-defined SQL functions are allowed when each has a portable equivalent (see the portability rule below).
- **Amended:** 2026-12-12 by the owner, while implementing #134: the app refuses to start on a database whose schema is newer than its newest migration (see the startup rule below).
- **Amended:** 2026-12-25, while implementing #211: every copy is checked before it gets its name, and a migration does not run without one (see the backup rules below).
- **Amended:** 2026-12-25, while implementing #212: copies are kept by age instead of the newest 14, and also go to a second folder the owner chooses.
- **Amended:** 2026-12-25, while implementing #213: a copy is restored at the start, before the database opens, and a missing database is never replaced by an empty one unasked (see the restore rules below).

## Context

The MVP is a Windows desktop app for one workshop PC with a few users taking turns. In phase 2 the desktop app hosts a LAN server for tablets (ADR 0006), so the database file is still opened by one process only. Workshops have no administrator, so the database must need no installation, service or passwords, and backup must be simple. The legacy app already uses SQLite with Flyway. The new modules are tested against PostgreSQL in Testcontainers, but no database has been chosen. See the [MVP architecture reference](../artifacts/2026-11-21-mvp-architecture/index.html), section "Technologies".

## Decision

We will use SQLite in WAL mode as the embedded database, with the `xerial` JDBC driver, the SQLite dialect from `hibernate-community-dialects` and Flyway migrations written by hand (`ddl-auto: validate`).

- The database file lives in `%LOCALAPPDATA%\Twister` by default; the path can be changed in settings.
- Money is stored as integer minor units, because SQLite has no exact decimal type. UUIDs are stored as text. Every aggregate table has a `version` column for optimistic locking. Tables are `STRICT`.
- Online backup with `VACUUM INTO` at startup, daily and on exit. The newest copy of each of the last 14 days stays, and one a week for the last nine weeks. Days and weeks without a copy do not count, so a workshop that was closed for a month keeps its history. Only files with names the app generates are ever deleted.
- The owner may choose a second folder, such as another drive. It receives finished copies only, after the copy beside the database is made, with those it missed while the drive was away, and is thinned out by the same rules, so each installation needs a folder of its own; a drive that is slow, full or away never holds up or fails the first copy. The folder is never created, as another drive may have taken the letter. It is remembered in `backup.properties` of the data folder and not in the database, because it belongs to the PC and has to be known when the database is lost.
- Settings show where the copies are and how old the last good one is. The owner is warned on the first screen once copying has failed and the last good copy, in either place, is two days old.
- A copy is written under a temporary name, checked with `quick_check` and `foreign_key_check`, flushed to the disk and only then renamed, so every `twister-*.db` in the folder can be restored. A failed copy leaves no file.
- With migrations pending on a database that holds data, the start is refused when the copy fails, and nothing is migrated: an older build refuses a migrated database, so that copy is the only way back. With nothing to migrate, a failed copy does not stop the start. The copy before a migration is named after the schema version it holds (`twister-<time>-schema-14.db`) and does not take the place of a day or a week: the newest copy of each of the last three schema versions stays.
- A copy is restored by the next start, before the data source opens the database. Choosing it in Settings checks it and leaves it beside the database as `twister.db.restore`; the file itself is the request, so a second drive may be unplugged after that. The start moves `twister.db` with its `-wal` and `-shm` to `replaced/<time>` and renames the waiting file last. Moving them together matters: SQLite would replay an old `-wal` over the restored file. A start cut off in between is finished by the next one, and one that cannot move the files puts them back; until then they wait in `replaced/unfinished`, so that both see what was moved before. Nothing in `replaced` is deleted by the app.
- When the database is missing or has no tables although there are copies, a second folder or a `-wal` file, or when it is not a readable database, the start stops before anything is created and asks: restore a copy, choose a file, quit or, if it is missing, begin with an empty one.
- At startup, before the backup and the migrations, the schema version in Flyway's history is compared with the newest migration of the build. A database from a newer version stops the start with a message to update the app and both versions, and is left untouched; an empty or older database migrates as usual. Flyway alone would only warn, as its default `ignoreMigrationPatterns` (`*:future`) accepts newer applied migrations.
- Every schema change ships as a new versioned migration (`V<n>__…`). Repeatable migrations are not used: an older build would see a newer repeatable as outdated and replay its own SQL, which the version check above cannot catch. The check also assumes histories made by our migrations only, without `flyway baseline`.
- SQL stays portable (no SQLite-only features beyond `STRICT`), so that moving to PostgreSQL later is a migration task, not a rewrite.
- App-defined SQL functions, registered in Java on every connection, are the one exception, for what SQLite's built-ins cannot do. Each is documented with an equivalent that a migration can create on another database. `tw_fold(text)` folds text for case-insensitive search, lowercase with `ё` read as `е`; SQLite's `lower()` folds only ASCII. Its PostgreSQL equivalent is `lower(replace(text, 'ё', 'е'))`.
- Repository tests run against a real SQLite file in a temporary folder with the production migrations. Testcontainers stays in the build for future PostgreSQL work, but is not the default for persistence tests.

## Options considered

- **SQLite** — one file, nothing to install, online backup, supported by Flyway. Cons: one writer at a time, same machine only, community-maintained Hibernate dialect, limited `ALTER TABLE`.
- **H2 (file mode)** — dialect in Hibernate core, server mode available. Rejected: file compatibility broke between minor versions (2.1.214 → 2.2.220 needed dump and restore), a risk for customer data on every upgrade.
- **HSQLDB** — embedded and server modes. Rejected: slow releases, small community.
- **Embedded PostgreSQL (zonky)** — same database as a future server. Rejected: described by its authors as a testing library; on Windows it runs a separate process and may need extra runtimes.
- **Installed PostgreSQL** — most robust for network and cloud use. Rejected for now: needs installation and administration in the workshop. Revisit in phase 5 if Twister runs for several workshops.

## Consequences

- No database setup for users; backup and restore are file operations.
- The Hibernate SQLite dialect is not tested in Hibernate's CI, so our own repository tests on SQLite are the safety net.
- Schema changes that SQLite cannot do with `ALTER TABLE` need the table-rebuild pattern in migrations.
- Follow-up: persistence on SQLite (migrations V1, adapters, backup) in M2; the desktop skeleton in M1 connects to an empty SQLite database.
