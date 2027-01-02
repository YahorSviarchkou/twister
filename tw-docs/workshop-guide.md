# Set up and update Twister in a workshop

For the person who looks after the workshop's computer. You need about an hour, a second drive (a USB stick will do) and a printer.

## Before the first start

1. **Encrypt the disk.** Twister does not encrypt its data: whoever gets the disk can read your customers' names and phones. Open Windows Settings → Privacy & security → Device encryption and turn it on. Windows Pro has BitLocker instead: search for "Manage BitLocker".
2. **Keep the recovery key somewhere else.** Without it, an encrypted disk cannot be read after some repairs of the computer. Print the key or save it in a password manager. If the computer uses a Microsoft account, check that the key is at <https://aka.ms/myrecoverykey>. Never keep it only on this computer.
3. **Choose the Windows account.** Twister is installed for one Windows account and keeps its data in it. Make one account for the workshop, with a password, and always work in it. Staff do not need accounts of their own: they sign in inside Twister. Another Windows account would start with an empty Twister.

The data is in `%LOCALAPPDATA%\Twister`. To open the folder, paste this into the address line of Explorer. Do not move it.

> [!WARNING]
> Keep the live data on the computer's own disk. Do not put this folder into OneDrive, Google Drive, Dropbox or on a network drive: the database can be damaged. Finished backup copies may go there, see below.

## Install

1. Twister needs 64-bit Windows 10 version 1903 or newer. Download `Twister-<version>-setup.exe` from the [releases page](https://github.com/YahorSviarchkou/twister/releases).
2. Run it. Windows warns about an unknown publisher, as the file is not signed yet: choose "More info", then "Run anyway". If Smart App Control blocks it with no such choice, stop and ask the developer.
3. Start Twister and enter the owner's name and PIN.
4. Save the **recovery code**. It is shown once and is the way back if the only owner forgets the PIN. Keep it on paper or in a password manager.
5. Fill in the workshop's details in Settings, with the currency and the warranty, add the staff and print a test receipt.

## Backup copies

Twister copies its database at the start, once a day and when it is closed. These copies are on the same disk, so they do not help when the disk breaks.

1. Open Settings → Backup copies → Second folder → Choose… and pick a folder on another drive. A folder of OneDrive or a similar service is fine too: it gets finished copies only. Each computer needs a folder of its own.
2. Press "Copy now" and check that a file `twister-….db` appeared in the folder.
3. Copies hold all customers and are not encrypted. Lock the drive away, or encrypt it too.

Twister warns on the Summary screen when copying has not worked for two days. Do not put it off.

### Try a restore once

Do this before the real work begins, so that you know how it goes.

1. Register a customer "Test one" and press "Copy now".
2. Register a customer "Test two".
3. In Settings → Backup copies press "Restore…", pick the newest copy and confirm. Twister closes.
4. Start it again. "Test one" is there and "Test two" is gone: the restore works.

Everything entered after the copy is lost in a restore. The data from before it is kept in the folder `replaced` beside the database.

If the computer itself is lost, install Twister on the new one. Start it, create any owner, then choose "Restore…" → "Another file…" and pick the newest copy from the second drive. After that the staff and PINs are those of the copy. Then choose the second folder again and press "Copy now": the new computer does not know it yet, and without it its copies stay on its own disk only.

## Update

1. Finish the open work and close Twister. It makes a copy as it closes.
2. Open the second folder and check that its newest copy was made just now, after the last thing you entered. A copy from the morning is not enough. If there is no such file, start Twister again, press "Copy now" in Settings and look for the reason before you update.
3. Run the new setup file. It installs over the old version and does not touch the data.
4. Start Twister. If the database has to change, Twister first makes one more copy, with `schema` in its name. If that copy fails, nothing is changed and Twister says so.
5. Open an order and print something before the next customer comes.

Keep the setup file of the version you had.

### Go back to the earlier version

> [!WARNING]
> If the update changed the database, everything entered since the update is lost when you go back. Write it down first.

1. Close Twister and run the setup file of the earlier version. At its last page, leave "Launch Twister" ticked.
2. If Twister starts, you are done.
3. If it says that the database was created by a newer version, open `%LOCALAPPDATA%\Twister`. Turn on View → Show → File name extensions in Explorer.
4. Make a new folder there, named `after-update`, and move `twister.db` into it, together with `twister.db-wal` and `twister.db-shm` if they are there. Move them, do not delete them: they hold everything entered since the update.
5. Start Twister. It says that it cannot find its database and lists the copies. Choose the newest one from **before** the update, by its date and time. Twister checks the copy first; a copy made after the update is refused, and you can choose another.
6. Look at the last orders. Everything entered before the update must be there.

If there is no copy from right before the update, stop: choose "Quit", move the files back from `after-update`, install the newer version again and ask the developer.

## Payment and the work receipt

Twister is not connected to a payment terminal or a cash register. It only notes what was paid.

1. Before the customer pays, you can open the order and press "Work receipt": the page shows the work, the parts and what is still to pay.
2. Take the payment as you always do, and give the customer the slip of your terminal or till.
3. Press "Hand over" and enter the amount and how it was paid. Twister then offers the work receipt with the payment on it. You can also print it later from the order.

The work receipt is not a fiscal receipt and says so. Ask your accountant which document your workshop has to give for a payment.

## Spares in stock

Finishing a work item takes its parts off the stock. Taking the work back puts them there again.

- **Count with the work in progress in mind.** Parts that a mechanic has taken for unfinished work are still in the stock: add them to what lies on the shelf. Otherwise they are taken off twice.
- **After a delivery** or a count, the owner opens the spare in Spares, presses "Edit" and enters the new number. If a repair changed the stock in the meantime, Twister asks to check the number and save again.
- **If there were too few**, Twister says so when the work is finished, and the work is finished all the same. Usually the number in Twister was wrong: count the spare and correct it.

## When a customer asks about their data

- **To change it:** open the customer in Customers and press "Edit". Receipts that were printed stay as they are.
- **To remove it:** Twister cannot delete a customer yet, as orders and payments refer to them. Replace the name with a neutral one such as "Removed customer", and clear the phone and email. What was written in the complaint, the diagnosis and notes of past orders stays.
- **Copies** made earlier still hold the old data. Twister thins them out by itself: a copy for each of the last 14 days with work and for nine weeks. Copies with `schema` in the name and the folders `replaced` and `after-update` stay longer; delete those by hand once you no longer need them.
- Some records have to be kept by law, for example for taxes. Ask your accountant before you remove anything.

## Background

[ADR 0009](adr/0009-sqlite-as-embedded-database.md) explains the database and its copies, [ADR 0010](adr/0010-users-roles-and-pin-sign-in.md) sign-in and what a PIN does not protect, [ADR 0011](adr/0011-per-user-windows-installer.md) the installer.
