# 0010. Sign in staff with a PIN and check fixed role permissions on the shared PC

- **Status:** Accepted
- **Date:** 2026-12-05
- **Deciders:** project owner (accepted 2026-12-05)
- **Amended:** 2026-12-06 while implementing #49: customer use cases and vehicle registration join the matrix with `CUSTOMER_VIEW` (every role) and `CUSTOMER_MANAGE` (owner and front desk).
- **Amended:** 2026-12-06 while implementing #48: the order board and the order card join the matrix with `ORDER_VIEW` (every role), and ChangeDueDate (from #51) is listed under `ORDER_ACCEPT`, which it has always checked.
- **Amended:** 2026-12-06 while implementing #52: the service price list and the spares join the matrix with `REFERENCES_VIEW` (every role) and `REFERENCES_MANAGE` (owner only).
- **Amended:** 2026-12-06 while implementing #70: the vehicle types and brands of the vehicle forms (ListVehicleChoices) join `CUSTOMER_VIEW`, and adding a vehicle brand (AddVehicleBrand) joins `CUSTOMER_MANAGE`, so the front desk can add the brand it needs while registering a vehicle.
- **Amended:** 2026-12-06 while implementing #73: ChangeWorkshop joins the matrix with `WORKSHOP_MANAGE` (owner only); ShowWorkshop needs no permission, only a signed-in person, as documents of every role print the workshop's details.
- **Amended:** 2026-12-12 while implementing #41: an owner who forgets the PIN recovers with a recovery code (see "Recovery code" below and `tw-docs/research/tw-41-owner-recovery/`).
- **Amended:** 2026-12-12 while implementing #139: the owner can switch the workshop to name-pick sign-in without PINs (see "Sign-in mode" below).
- **Amended:** 2026-12-12 for #154: the recovery code window has a "Copy" button and shows the code in a selectable read-only field, so the owner can keep it in a password manager; closing the window clears the clipboard if it still holds exactly the code. The owner accepts that other programs can read the clipboard and that Windows clipboard history (Win+V) and cloud clipboard sync keep a copy the app cannot remove. Only an exact match of the code is cleared: a partial selection or a reformatted copy stays. The clear runs on every close of the window, including a normal exit of the app, but not when the process is killed. This supersedes the earlier "no copy button" reasoning (the clipboard is shared and Windows keeps its history).
- **Amended:** 2026-12-13 while implementing #143: a person without a PIN can set their first PIN from the shell, in either sign-in mode (see "Sign-in mode" below).
- **Amended:** 2026-12-13 for #153: the sign-in mode is shown and switched in Settings, in its Sign-in section; the Staff screen shows only a short notice with a link to Settings while PIN sign-in is off (see "Sign-in mode" below).
- **Amended:** 2026-12-24 while implementing #159: the summary of the orders (ShowSummary) joins the matrix with `ORDER_VIEW` (every role); it is the first allowed screen of every role.
- **Amended:** 2027-01-01 while implementing #250: changes of who is an owner are confirmed with the PIN of the owner who makes them, and every change of a staff account is recorded (see "Changes of staff accounts" below).
- **Amended:** 2027-01-02 while implementing #230: ReopenWorkItem joins `WORK_ITEM_CHANGE`, and ReturnToDiagnosis joins the matrix with `ORDER_RETURN_TO_DIAGNOSIS` (every role), as a wrong estimate is noticed by the mechanic or while the front desk talks to the customer.

## Context

The MVP runs on one workshop PC that the front desk and the mechanics take turns at (ADR 0009). Status histories and approvals already record who acted (`CurrentActor`), but nothing says who that is: there are no users, no sign-in and no permissions, and any signed-in person could approve an estimate. The legacy `User` with login, password and the roles ADMIN, WORKER and ACCOUNTANT was never used by the new modules. Workshops have no administrator, so access must be set up by the owner on the first start and must not get in the way of quick turns at the desk.

## Decision

We will have staff accounts with fixed roles, sign-in by PIN and a role-based permission check in the use cases.

- **Roles** are fixed: `OWNER`, `FRONT_DESK`, `MECHANIC`. A person can hold several roles; their permissions are the union.
- **Permissions** are checked by the use cases through the `AccessPolicy` port, before anything is loaded. The default matrix:

  | Use case | Permission | Owner | Front desk | Mechanic |
  |---|---|---|---|---|
  | ShowBoard, ShowSummary, OpenOrder | `ORDER_VIEW` | yes | yes | yes |
  | AcceptOrder, ChangeDueDate | `ORDER_ACCEPT` | yes | yes | no |
  | StartDiagnosis, RecordDiagnosis, AddWorkItem, SubmitEstimate, CloseWithoutRepair | `ORDER_DIAGNOSE` | yes | no | yes |
  | ApproveEstimate, DeclineEstimate | `ORDER_APPROVE_ESTIMATE` | yes | yes | no |
  | ReturnToDiagnosis | `ORDER_RETURN_TO_DIAGNOSIS` | yes | yes | yes |
  | CancelOrder | `ORDER_CANCEL` | yes | yes | no |
  | ChangeWorkItemStatus, ReopenWorkItem | `WORK_ITEM_CHANGE` | yes | no | yes |
  | HandOverOrder, with the payment taken then | `ORDER_HAND_OVER` | yes | yes | no |
  | RecordPayment (payments and corrections) | `ORDER_TAKE_PAYMENT` | yes | yes | no |
  | FindCustomers, ListVehicleChoices | `CUSTOMER_VIEW` | yes | yes | yes |
  | RegisterCustomer, UpdateCustomer, RegisterVehicle, AddVehicleBrand | `CUSTOMER_MANAGE` | yes | yes | no |
  | ListServiceTypes, ListSpares, ListSpareChoices | `REFERENCES_VIEW` | yes | yes | yes |
  | AddServiceType, ChangeServiceType, AddSpare, ChangeSpare, AddSpareType, AddSpareBrand | `REFERENCES_MANAGE` | yes | no | no |
  | Users: list, create, update, reset PIN, deactivate, reactivate | `USERS_MANAGE` | yes | no | no |
  | ChangeWorkshop | `WORKSHOP_MANAGE` | yes | no | no |

  Signing in, the list of people to sign in as and changing one's own PIN need no permission. ShowWorkshop needs a signed-in person of any role.
- **Sign-in** is by PIN only: 4 to 6 ASCII digits for everyone, no passwords. PINs are stored as BCrypt hashes (`{bcrypt}` prefix, so the algorithm can change later). Five wrong PINs in a row lock that person for one minute; the counter is kept in memory and is lost on restart.
- **Sign-in mode** (since #139): `PIN` (the default, as above) or `NAME_PICK`, stored in `access_settings`; no row means `PIN`. In `NAME_PICK` a person signs in by picking their name, and actions stay attributed to them, but anyone at the PC can pick any name, an owner's included, and get that person's permissions. This is the owner's choice: switching PIN off with more than one active person needs an explicit confirmation of a warning that says so.
  - The mode is shown and switched in the Sign-in section of Settings (since #153), which only those with `USERS_MANAGE` see; the other sections of Settings need `WORKSHOP_MANAGE`. While PIN sign-in is off, the Staff screen shows a one-line notice with a link to Settings.
  - Only an active owner switches the mode, after re-entering their PIN; the change is recorded in `access_events`. Switching PIN off first issues the owner a recovery code if they have none, so a forgotten owner PIN can still be recovered. Switching PIN on ends the current session.
  - The use case itself refuses to switch PIN off without the confirmed warning while other active people exist, and a name-pick session ends when PIN mode is switched on, whoever started it.
  - In PIN mode an account without a PIN cannot be reactivated or change roles until an owner gives it a PIN with Reset PIN.
  - An owner always has a PIN, in both modes (creation, promotion to owner and reactivation of an owner require one). Other people may have no PIN in `NAME_PICK`; when PIN mode returns, they set their PIN at their first sign-in, and the switch lists who has none, because whoever signs in first sets it.
  - A signed-in person without a PIN can also set their first PIN from the shell ("Set PIN" in the person menu), in either mode; it acts only on the signed-in person, and someone who has a PIN changes it with the current one. In `NAME_PICK` this means whoever picks a name can set that person's first PIN without notice, and the person then no longer appears among those without a PIN when the owner turns PIN sign-in back on. An owner's Reset PIN is the remedy.
  - The shell's "Sign out" (Ctrl+L) works in both modes; the idle lock works only in `PIN` mode.
  - A future LAN or web client always requires a PIN.
- **Idle lock:** after 10 minutes without input the app locks and shows the sign-in screen (`twister.access.idle-lock`, `0` turns it off). Input dialogs that were open are hidden and come back for the same person; for anyone else they are discarded first. PINs typed in them are cleared (since #243).
- **First run:** with no accounts, the app asks for the owner's name and PIN. Setting up a first owner is refused once any account exists.
- **Accounts** live in SQLite (`user_accounts`, `user_account_roles`). They are deactivated, never deleted, so that histories keep their authors. At least one active owner must remain, and an owner cannot change their own roles or deactivate themselves.
- **Changes of staff accounts** (since #250):
  - Creating an owner, giving or taking the owner role, and resetting the PIN of, deactivating or reactivating an owner ask for the PIN of the owner who does it. Other changes of staff ask for nothing more.
  - A wrong PIN there, or a wrong current PIN when a person changes their own, counts together with wrong PINs at the sign-in against the one-minute lock.
  - New accounts, changed roles (with the roles before and after), deactivation, reactivation and PIN resets are recorded in `access_events` in the same transaction; a changed name is not.
- **No Spring Security** in the desktop: it is built for web requests and filters. Only `spring-security-crypto` is used, for the hashing.
- **Recovery code** (since #41): every owner has one code of 8 symbols from `23456789ABCDEFGHJKMNPQRSTVWXYZ` (no look-alikes), shown as `XXXX-XXXX`, about 39 bits. It is shown once, when it is issued, and the owner confirms they saved it; the database keeps only a `{bcrypt}` hash. Input ignores case, spaces and hyphens and reads letters typed in the Russian or Ukrainian layout as the Latin letters on the same keys.
  - It is issued at first run, from the shell after re-entering the PIN (the old code dies at once), after each recovery, and offered at sign-in to an owner without a confirmed code.
  - The window lets the owner copy the code (since #154) and advises a password manager or paper, away from this PC's unprotected files.
  - "Forgot PIN?" under the PIN field, while an owner is picked, takes the code and a new PIN, signs the owner in and issues a new code: a code works once. It resets only that owner's PIN and changes no roles or accounts. Wrong codes count together with wrong PINs against the one-minute lock; a malformed code is not counted.
  - Deactivating an owner, removing the owner role, or another owner resetting their PIN deletes the code; changing one's own PIN keeps it. An owner cannot reset their own PIN in Staff.
  - Recoveries and owner PIN resets are recorded in `access_events`, numbered in the order they are stored. Every owner except the one who did it sees them once at their next sign-in, so an owner whose PIN was reset by another learns of it (since #250); they are read by that number rather than by time, as the PC clock may go back; an owner's tile says for seven days that the PIN was changed with the recovery code.
  - Recovery is available only at the PC, never through the LAN server (ADR 0006) or a future web client. There is no vendor master code and no reset flag. SMS is never used for recovery; email recovery belongs to the cloud phase and its own ADR.

## Threat model

The PIN keeps colleagues from acting under each other's names; it is not protection against someone with access to the files. The SQLite file is not encrypted, and a 4 to 6 digit PIN has at most a million values, so anyone who copies the file can find a PIN from its hash in reasonable time, or simply edit the tables. Protecting the data at rest is the job of the Windows account and disk encryption. The lockout only slows down guessing through the app.

The recovery code is a bearer key to the owner's account: whoever holds the sheet can take the owner's rights. About 39 bits are enough because guessing through the app is limited to five tries a minute, and a copy of the file already gives full control, so a stronger code would protect nothing more. A colleague who types wrong codes can lock the owner out for a minute; this is accepted. A sheet left at the PC is a residual risk that the notices to other owners and the tile message make visible rather than prevent.

## Options considered

- **Login and password per person** — familiar, but slow for turns at the desk and easily written on a sticky note; the shared PC is not a web service.
- **Spring Security in the desktop** — complete, but its model is HTTP requests and filters; the desktop needs only a hash and a check in the use cases.
- **Permissions configurable per workshop** — flexible, but needs a screen and storage for the matrix before the first workshop has asked for it. Fixed roles can grow into it later.
- **No sign-in, a name picker only** — fastest, but anyone could approve an estimate as the owner. Since #139 it is an opt-in mode that the owner chooses, not the only one.

## Consequences

- Every order, customer, price list and spare use case asks `AccessPolicy` first; a denied action changes nothing and publishes nothing.
- The desktop shell shows a sign-in overlay, filters the menu by permission and resets to the first allowed screen when another person signs in.
- The session is one per PC. A person who switches users while a background task of the previous one is still running gets that task attributed to the new person, because the actor is read when the use case runs. Tasks are short, so this is accepted.
- A forgotten owner PIN is recovered with the owner's recovery code; an owner who has lost both the PIN and the code needs a second owner or help from us at the PC.
- The legacy `User` and `Role` of tw-core and their persistence classes are removed.
