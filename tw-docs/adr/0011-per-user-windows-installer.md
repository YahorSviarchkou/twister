# 0011. Ship the desktop app as a per-user Windows installer with its own Java runtime

- **Status:** Proposed
- **Date:** 2027-01-01
- **Deciders:** project owner (to confirm); drafted while implementing #210

## Context

A workshop has to install and update the app without a developer and, on a shared PC, often without administrator rights. The legacy app is packaged with `jpackage` and Inno Setup by a workflow that only fits the old layout. Three facts of the platform matter:

- JavaFX and SQLite unpack their native libraries into the user's profile when they come as jars, and JavaFX does not support being on the class path.
- Java loads native libraries through functions of Windows that take the code page of the process. For a user whose name is outside the code page of the system, such as a Georgian name on a Russian Windows, a program in the profile does not start.
- The legacy installer uses the folder `Programs\Twister`, and its app keeps the database there.

## Decision

We will build an app image with `jlink` and `jpackage` and put it into one setup file with Inno Setup.

- **Runtime.** All of Java SE, the locale data and the JavaFX modules are linked into the runtime, the libraries of JavaFX lie in its `bin`, that of SQLite in `app\native`. Nothing is unpacked at a start. Our jars and the other libraries stay on the class path.
- **Code page.** The manifest of `Twister.exe` asks for UTF-8 (`src/windows/use-utf8-code-page.ps1`), so any user name works. This needs Windows 10 1903, the oldest Windows the installer accepts.
- **Installer.** For the current user only, in `%LOCALAPPDATA%\Programs\Twister Desktop`. An upgrade closes the running app as its own close button does, waits for it to end, which includes its copy of the database, and replaces the program folder. The version before is kept aside until the new one is complete, and comes back if the setup fails or is cancelled. An app that does not close, as with an open dialog, stops the setup: it is never ended by force. The data in `%LOCALAPPDATA%\Twister` is never touched, also not by uninstalling.
- **Versions.** A tag `vX.Y.Z` is the version. Its workflow builds, installs, starts, upgrades and uninstalls the app and leaves a draft release with the installer and its SHA-256, which the owner publishes. A moved tag fails it; only a rule of the repository can keep tags from moving. Earlier installers stay in their releases. The numbers go on from 2.0.0, as 1.0.0 was the legacy app. Going back to an earlier version needs the copy of the database made before the upgrade (ADR 0009).
- **Notices.** `licenses` has the licences of the bundled libraries, generated from their jars and POMs, of the fonts, and of JavaFX, whose jars have none (`src/windows/licenses`). Those of Java are in `runtime\legal`.
- **No signature.** Windows warns about an unknown publisher, and Smart App Control blocks the app where it is on. We will buy a certificate if it is on at the workshop's PC or when a second workshop appears.

## Options considered

- **Inno Setup** (chosen): per-user installs, a script that can close the running app, Russian texts, already known from the legacy app. Needs a tool outside Gradle, which the GitHub runners have.
- **MSI from `jpackage`**: no second script. Rejected: needs WiX, and it cannot remove the jars of the earlier version or ask in Russian without replacing its templates.
- **MSIX**: clean updates. Rejected: it must be signed, and it redirects the writes to the profile that the data folder depends on.
- **The Boot jar with an installed Java**: smallest. Rejected: the workshop would have to keep a Java runtime.

## Consequences

- The installer is about 80 MB and the installed app about 190 MB; every update is a full download.
- The packaged app has JavaFX as modules, and tests and `bootRun` have it on the class path. `installer-windows` in `check.yml` starts the packaged one for every pull request.
- A new dependency with a native library needs the same treatment as SQLite, or it unpacks into the profile.
- There is no update from inside the app: the workshop runs a newer setup file.
