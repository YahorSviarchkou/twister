# Twister

Software for repair workshops of bikes, kick scooters and e-scooters: from accepting a vehicle at the front desk to handing it back to the customer.

> [!NOTE]
> Twister is in early development. It is not ready for real use yet, and things change quickly. The first goal is one real workshop running a whole season on it.

## What it does

A repair order follows the workshop's path:

**Intake → Diagnosis → Estimate approval → Repair → Ready → Handover**

The desktop app can already:

- accept a vehicle in three steps: customer, vehicle, complaint and due date;
- print intake documents with a QR-coded tag, on A4 or an 80 mm receipt roll;
- run an order: diagnosis, work items with parts, estimate approval with who approved it and how, waiting for parts, the order's history;
- record deposits, payments and refunds, show what is still due, and find vehicles handed over with a debt;
- keep customers and their vehicles, with a service book of past repairs for each vehicle;
- keep a price list of services and a list of spares;
- sign staff in by PIN, with roles for the owner, the front desk and mechanics, and lock itself when nobody uses it;
- speak English and Russian.

Coming next: documents for the completed work, a tablet mode for mechanics at the stand and "your bike is ready" notifications. The plan is in the [product phases](tw-docs/notes/2026-11-15-product-rethink.md#phases), the work in [Issues](https://github.com/YahorSviarchkou/twister/issues).

## Run it

You need JDK 25.

```shell
gradlew.bat :tw-app-desktop:bootRun    # Windows
./gradlew :tw-app-desktop:bootRun      # Linux, macOS
```

On the first start the app asks you to create the owner's account. On Windows it keeps its data, an SQLite database, in `%LOCALAPPDATA%\Twister`; `--args=--twister.data-dir=<folder>` moves it.

## Built with

Java 25, Spring Boot 4, JavaFX 27 with AtlantaFX, SQLite with Flyway migrations, Gradle.

## Project layout

| Module | What |
|---|---|
| `tw-core` | Domain model: the repair order and its state machines, no Spring |
| `tw-workflow` | Use cases, services, ports |
| `tw-persistence-api` | Storage: JPA entities, repositories, database migrations |
| `tw-fx-javafx-starter` | Spring Boot starter for JavaFX screens |
| `tw-app-desktop` | The desktop app |
| `tw-docs` | Documentation: notes, architecture decisions, diagrams |
| `legacy` | The previous monolithic app, kept for reference |

`tw-app-web` and `tw-fx-plugin-*` are placeholders for later phases and are not part of the build.

## Development

```shell
./gradlew check            # tests, formatting and coverage checks of every module
./gradlew spotlessApply    # format the code
gradlew.bat :tw-app-desktop:installer    # build the Windows installer, needs Inno Setup 6
```

## Documentation

[Browse the Twister documentation](https://yahorsviarchkou.github.io/twister/) for project notes and rendered diagrams.

Architecture decisions are listed in the [ADR index](tw-docs/adr/README.md). For offline access, see [how to run the viewer locally](tw-docs/README.md#open-the-viewer).
