# Twister today

As of 2026-12-13, the project is building a desktop MVP for one real repair workshop. The goal is to run a full workshop season in Twister.

## What the desktop app supports

- **Intake.** Find or register the customer and vehicle, record the complaint and due date, and accept the order. Print an intake receipt and a QR order tag on A4 or an 80 mm roll.
- **Repair.** Record diagnosis, add work and parts, agree the estimate, track parts on order, and propose extra work found during repair. Review the status history and hand the vehicle over once the work is ready.
- **Payments.** Record deposits, several payments and corrections by cash, card or transfer. The card shows what is still due; handing over with a debt asks for a reason. Fiscal receipts come from your cash register.
- **Customers and stock.** Open a customer card and a vehicle's service book, maintain the service price list and spare-parts catalogue, and update stock quantities.
- **Workshop settings.** Set the details printed on receipts and the paper format. Assign staff roles and choose PIN or name-pick sign-in. Owners can use a recovery code to reset their own PIN.
- **Local data.** The desktop assembly runs on SQLite. Flyway migrates the database and the assembly keeps backups in the data folder.

Documents for the completed work, the tablet interface and customer notifications are planned. See the [product phases](notes/2026-11-15-product-rethink.md#phases) for the roadmap.

## How the code fits together

| Module | Responsibility |
|---|---|
| `tw-core` | Domain model, order aggregate and state machines |
| `tw-workflow` | Use cases, permissions and ports |
| `tw-persistence-api` | SQLite migrations and JPA/JDBC adapters |
| `tw-fx-javafx-starter` | JavaFX lifecycle, views, asynchronous tasks and i18n |
| `tw-app-desktop` | Desktop screens and application assembly |

Open the [current module graph](diagrams/modules-current.mmd), [order state machine](diagrams/state-order.mmd), [work-item state machine](diagrams/state-work-item.mmd) or [main SQLite tables](diagrams/db-schema.mmd). The web and plugin folders are parked outside the Gradle build. The legacy app has its own build.

## Run the desktop app

Use JDK 25 and run from the repository root:

```shell
gradlew.bat :tw-app-desktop:bootRun
./gradlew :tw-app-desktop:bootRun
```

Use the first command on Windows and the second on macOS or Linux. The app asks you to create the first owner on a fresh database. On Windows the default data folder is `%LOCALAPPDATA%\Twister`. The argument `--args=--twister.data-dir=<folder>` overrides it.

## Design history

The [ADR index](adr/README.md) records project decisions. The [November codebase analysis](notes/2026-11-15-codebase-analysis.md), [extension proposal](notes/2026-11-15-extension-architecture.md) and archive describe earlier states and proposals.
