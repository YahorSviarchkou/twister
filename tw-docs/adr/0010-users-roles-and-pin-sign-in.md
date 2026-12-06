# 0010. Sign in staff with a PIN and check fixed role permissions on the shared PC

- **Status:** Accepted
- **Date:** 2026-12-05
- **Deciders:** project owner (accepted 2026-12-05)
- **Amended:** 2026-12-06 while implementing #49: customer use cases and vehicle registration join the matrix with `CUSTOMER_VIEW` (every role) and `CUSTOMER_MANAGE` (owner and front desk).
- **Amended:** 2026-12-06 while implementing #48: the order board and the order card join the matrix with `ORDER_VIEW` (every role), and ChangeDueDate (from #51) is listed under `ORDER_ACCEPT`, which it has always checked.
- **Amended:** 2026-12-06 while implementing #52: the service price list and the spares join the matrix with `REFERENCES_VIEW` (every role) and `REFERENCES_MANAGE` (owner only).
- **Amended:** 2026-12-06 while implementing #70: the vehicle types and brands of the vehicle forms (ListVehicleChoices) join `CUSTOMER_VIEW`, and adding a vehicle brand (AddVehicleBrand) joins `CUSTOMER_MANAGE`, so the front desk can add the brand it needs while registering a vehicle.
- **Amended:** 2026-12-06 while implementing #73: ChangeWorkshop joins the matrix with `WORKSHOP_MANAGE` (owner only); ShowWorkshop needs no permission, only a signed-in person, as documents of every role print the workshop's details.

## Context

The MVP runs on one workshop PC that the front desk and the mechanics take turns at (ADR 0009). Status histories and approvals already record who acted (`CurrentActor`), but nothing says who that is: there are no users, no sign-in and no permissions, and any signed-in person could approve an estimate. The legacy `User` with login, password and the roles ADMIN, WORKER and ACCOUNTANT was never used by the new modules. Workshops have no administrator, so access must be set up by the owner on the first start and must not get in the way of quick turns at the desk.

## Decision

We will have staff accounts with fixed roles, sign-in by PIN and a role-based permission check in the use cases.

- **Roles** are fixed: `OWNER`, `FRONT_DESK`, `MECHANIC`. A person can hold several roles; their permissions are the union.
- **Permissions** are checked by the use cases through the `AccessPolicy` port, before anything is loaded. The default matrix:

  | Use case | Permission | Owner | Front desk | Mechanic |
  |---|---|---|---|---|
  | ShowBoard, OpenOrder | `ORDER_VIEW` | yes | yes | yes |
  | AcceptOrder, ChangeDueDate | `ORDER_ACCEPT` | yes | yes | no |
  | StartDiagnosis, RecordDiagnosis, AddWorkItem, SubmitEstimate, CloseWithoutRepair | `ORDER_DIAGNOSE` | yes | no | yes |
  | ApproveEstimate | `ORDER_APPROVE_ESTIMATE` | yes | yes | no |
  | CancelOrder | `ORDER_CANCEL` | yes | yes | no |
  | ChangeWorkItemStatus | `WORK_ITEM_CHANGE` | yes | no | yes |
  | HandOverOrder | `ORDER_HAND_OVER` | yes | yes | no |
  | FindCustomers, ListVehicleChoices | `CUSTOMER_VIEW` | yes | yes | yes |
  | RegisterCustomer, UpdateCustomer, RegisterVehicle, AddVehicleBrand | `CUSTOMER_MANAGE` | yes | yes | no |
  | ListServiceTypes, ListSpares, ListSpareChoices | `REFERENCES_VIEW` | yes | yes | yes |
  | AddServiceType, ChangeServiceType, AddSpare, ChangeSpare, AddSpareType, AddSpareBrand | `REFERENCES_MANAGE` | yes | no | no |
  | Users: list, create, update, reset PIN, deactivate, reactivate | `USERS_MANAGE` | yes | no | no |
  | ChangeWorkshop | `WORKSHOP_MANAGE` | yes | no | no |

  Signing in, the list of people to sign in as and changing one's own PIN need no permission. ShowWorkshop needs a signed-in person of any role.
- **Sign-in** is by PIN only: 4 to 6 ASCII digits for everyone, no passwords. PINs are stored as BCrypt hashes (`{bcrypt}` prefix, so the algorithm can change later). Five wrong PINs in a row lock that person for one minute; the counter is kept in memory and is lost on restart.
- **Idle lock:** after 10 minutes without input the app locks and shows the sign-in screen (`twister.access.idle-lock`, `0` turns it off).
- **First run:** with no accounts, the app asks for the owner's name and PIN. Setting up a first owner is refused once any account exists.
- **Accounts** live in SQLite (`user_accounts`, `user_account_roles`). They are deactivated, never deleted, so that histories keep their authors. At least one active owner must remain, and an owner cannot change their own roles or deactivate themselves.
- **No Spring Security** in the desktop: it is built for web requests and filters. Only `spring-security-crypto` is used, for the hashing.
- **No recovery** of a forgotten owner PIN yet.

## Threat model

The PIN keeps colleagues from acting under each other's names; it is not protection against someone with access to the files. The SQLite file is not encrypted, and a 4 to 6 digit PIN has at most a million values, so anyone who copies the file can find a PIN from its hash in reasonable time, or simply edit the tables. Protecting the data at rest is the job of the Windows account and disk encryption. The lockout only slows down guessing through the app.

## Options considered

- **Login and password per person** — familiar, but slow for turns at the desk and easily written on a sticky note; the shared PC is not a web service.
- **Spring Security in the desktop** — complete, but its model is HTTP requests and filters; the desktop needs only a hash and a check in the use cases.
- **Permissions configurable per workshop** — flexible, but needs a screen and storage for the matrix before the first workshop has asked for it. Fixed roles can grow into it later.
- **No sign-in, a name picker only** — fastest, but anyone could approve an estimate as the owner.

## Consequences

- Every order, customer, price list and spare use case asks `AccessPolicy` first; a denied action changes nothing and publishes nothing.
- The desktop shell shows a sign-in overlay, filters the menu by permission and resets to the first allowed screen when another person signs in.
- The session is one per PC. A person who switches users while a background task of the previous one is still running gets that task attributed to the new person, because the actor is read when the use case runs. Tasks are short, so this is accepted.
- A forgotten owner PIN with no second owner cannot be recovered from the app yet. A recovery code is a follow-up.
- The legacy `User` and `Role` of tw-core and their persistence classes are removed.
