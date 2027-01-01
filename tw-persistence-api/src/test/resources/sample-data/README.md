# Sample data

English sample data for trying the desktop app by hand (TW-106): `sample-data.sql`, one SQLite script. It is not part of the app: nothing loads it automatically, and it is not a migration. `SampleDataTest` loads it into a fresh database with the production migrations on every build, so it keeps up with the schema.

## What it contains

| What | How many |
|---|---|
| Staff | 5 accounts (see below) |
| Customers | 120, more than two pages of 50: 6 regulars with 5 to 10 orders, 12 with 3 or 4, 26 with 2, 62 with 1, 14 with none (some without a phone). English names, a few with letters outside ASCII (Müller, Zoë, José Martínez, Øster) or apostrophes (O'Brien, O'Connor, D'Souza), three with a patronymic. Phones are fictional (`+44 7700 900xxx`, `+1 202 555 01xx`), emails are on `example.com`/`.org`/`.net` |
| Vehicles | 150: 70 bikes, 25 kick scooters, 55 e-scooters of 21 brands (23 in the brand list), on the vehicle types the migrations seed |
| Price list | 42 services |
| Spares | 60, of 16 types and 19 brands; some are out of stock |
| Orders | 200 over the last six months: 14 accepted, 14 in diagnosis, 12 awaiting approval, 16 in progress, 10 waiting for parts, 14 ready (some closed without repair), 105 handed over, 15 cancelled (from every status a cancellation can start from). Open orders include overdue ones, ones due today and ones due later |

Orders have complaints (a few left empty), diagnoses (some long and on several lines), diagnosis fees, estimates with services and parts, approvals in person, by phone, by messenger and automatic ones, items the customer declined, waits for parts and the full status history of every order and work item. Handed-over orders are paid at the handover, except a few that still owe a half. Older orders keep the lower prices they were charged before a price rise.

The workshop's details are left empty, so the Settings screen still shows the first set-up.

## Staff

The order histories need staff accounts, so the script adds them. Sign in with these PINs:

| Name | Roles | PIN |
|---|---|---|
| Olivia Bennett | Owner | 1111 |
| Sam Carter | Front desk | 2222 |
| Mike Novak | Mechanic | 3333 |
| Dana Reyes | Front desk, Mechanic | 4444 |
| Tom Hughes | Mechanic, deactivated (left two months ago; his name is in the older histories) | 5555 |

## Dates

Every time and due date is computed when the script runs, relative to that moment: an order accepted "two hours ago" or due "today" is so on the day you load the data. Times are stored in UTC as the app stores them; due dates and order number years follow the computer's local calendar. Order numbers are given per year in the order of acceptance, and the app's next intake continues after them.

## How to load it

You need the `sqlite3` command-line tool, version 3.37 or newer: from <https://sqlite.org/download.html>, "Precompiled Binaries for Windows", the `sqlite-tools-win-x64-*.zip`. Unpack it and put the folder on `PATH`, or call `sqlite3.exe` by its full path.

**Never load it into your real data folder `%LOCALAPPDATA%\Twister`.** The script refuses a database that already has customers, orders, a price list or spares, but use a new folder anyway.

1. Start the app once on a new, empty folder, so that the migrations create the database (from the repository root, in `cmd`):

   ```
   gradlew.bat :tw-app-desktop:bootRun --args=--twister.data-dir=D:\twister-sample
   ```

   When it asks to create the owner, close the app without creating one: the sample data brings its own staff. (If you did create one, nothing breaks; that person is simply one more owner.)

2. Make sure the app is closed, then load the script from the repository root:

   ```
   sqlite3 -bail D:\twister-sample\twister.db ".read tw-persistence-api/src/test/resources/sample-data/sample-data.sql"
   ```

   `-bail` stops at the first error; the script runs in one transaction, so a stopped load writes nothing. The script turns it on itself as well (`.bail on`), in case it is fed in another way.

3. Start the app on the same folder and sign in with a PIN from the table above:

   ```
   gradlew.bat :tw-app-desktop:bootRun --args=--twister.data-dir=D:\twister-sample
   ```

## How to reset

Close the app and delete the folder (`D:\twister-sample` above). It holds everything of that run: the database, its backups, the log and the window state. Then start again from step 1.
