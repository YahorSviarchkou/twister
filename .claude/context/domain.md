# Domain

Repair workshop for personal light vehicles (bikes, kick scooters, e-scooters): a customer brings a vehicle, the front desk accepts it, a mechanic diagnoses it, the customer approves an estimate, the work is done (possibly waiting for parts), an invoice is issued, the customer pays and takes the vehicle.

## Current model (`tw-core`)

- `domain.order`: the `RepairOrder` aggregate (plain Java, no setters) with its `WorkItem`s. The order refers to the customer by `CustomerId` and to the vehicle by `SubjectId` (UUIDs), has an `OrderNumber` (`2026-0142`), a complaint, a planned due date (`LocalDate`, required at intake, never before the workshop's today), an optional `DiagnosticReport` (findings + fee) and an optional `Approval`. A work item is a service type, `Money` labour and `PartLine`s (spare id, quantity, unit price fixed when added). Changes raise domain events (`OrderAccepted`, `OrderStatusChanged`, `WorkItemStatusChanged`, `EstimateReady`, `EstimateApproved`, `DueDateChanged`, all `OrderEvent`s with the order id), read with `pullEvents()`; `snapshot()`/`restore()` are for persistence.
- Due date: the domain does not know the workshop's zone, so callers pass `today` (use cases take it from the `Clock` bean's zone). It moves (`changeDueDate`) until the order is handed over or cancelled, never into the past; the history holds only status changes, so a move is recorded by the `DueDateChanged` event. `isOverdue(today)`: the due date has passed and the order is not READY, HANDED_OVER or CANCELLED (READY means the work is done).
- Estimate approval: `ApprovalPolicy` approves automatically strictly below a threshold (`twister.order.approval.no-call-below` in minor units, default 0 = always ask); otherwise staff record the `ApprovalChannel` (in person, phone, messenger) and who approved. Partial approval = cancel items in Approval. The diagnostic fee is not part of the approved total.
- `domain.shared`: `Money(long minor)`, no currency (question 7a is postponed); `StatusChange` history entries; `DomainException` with i18n message keys. `domain.shared.fsm`: a table-driven `StateMachine` with guards that also lists the available actions.
- `domain.customer`: `Customer` record (`CustomerId`, surname and name required, optional patronymic, phone stored as digits with a leading `+`, email); it does not list its vehicles. `CustomerFilter` asks storage for name words or phone digits.
- `domain.vehicle`: `Vehicle` record of one customer (`VehicleId`, `CustomerId` owner, name, model, year, type, brand, country, description, sku, url), `VehicleId` (its value is the order's `SubjectId`), `VehicleType` (bike, kick scooter, e-scooter as reference data), `VehicleBrand`, `VehicleFilter` (also by owner).
- `domain.access` (ADR 0010): fixed `Role`s (`OWNER`, `FRONT_DESK`, `MECHANIC`, several per person, permissions are the union) and `Permission`s; the `UserAccount` aggregate (name, roles, `PinHash`, active flag, version; deactivated, never deleted); `Pin` (4 to 6 ASCII digits, hidden in `toString`); `Actor`, the signed-in person with the roles they had at sign-in.
- Still Lombok-based: references `Country`, `SpareBrand`, `SpareType`, `ServiceType` (price list), `Spare` (warehouse quantity and price; no longer linked to a vehicle type). Their prices are `BigDecimal` with two decimals; use cases convert to and from `Money` with `workflow.shared.Prices` (TODO tw-35).
- Status is the last entry of the order's or item's history; there is no separate status field.

## Current statuses (`tw-core`, see ADR 0005 and `../../tw-docs/diagrams/state-order.mmd`, `state-work-item.mmd`)

- Order: ACCEPTED → DIAGNOSIS → APPROVAL → IN_PROGRESS ⇄ WAITING_FOR_PARTS → READY → HANDED_OVER; DIAGNOSIS → READY when no repair is needed; CANCELLED (with a reason) from any state before READY, including a declined estimate. Submitting an estimate below the threshold approves it at once.
- The order moves IN_PROGRESS ⇄ WAITING_FOR_PARTS → READY by itself: it waits when every open item waits for parts and is READY when every non-cancelled item is DONE.
- Work item: CREATED → IN_PROGRESS → DONE; WAITING_FOR_PARTS from CREATED or IN_PROGRESS, back to IN_PROGRESS when parts arrive; CANCELLED before DONE. Items are added only in DIAGNOSIS; cancelling the order cancels its open items.
- Use cases in `tw-workflow` (`com.twister.workflow.order`): one command + handler per step, over the `OrderRepository` port. Accepting an order checks that the customer (`CustomerDao`) and the subject (`OrderSubjects` port, implemented by `vehicle.VehicleSubjects`) exist.
- Reading orders: `ShowBoard` (statuses, text, limit and offset; overdue first, then by due date and number) and `OpenOrder` (the card: header, diagnosis, approval, items with parts, histories with staff names, and the actions the aggregate allows on the order and each item) read flat views through the `OrderQueries` port, never aggregates for the board. The board text is an order number (`2026-0012`), plain digits (a number's sequence or a phone fragment), other digits (a phone fragment) or name words. Subjects are named through the `SubjectNames` port, which the vehicle side implements. After every commit that changed orders, `OrdersChanged` tells screens which orders to read again.
- Customers (`com.twister.workflow.customer`): `FindCustomers` (a query with a digit is a phone fragment compared by digits, otherwise name words; returns flat `CustomerMatch` rows with vehicles, order count and last visit), `RegisterCustomer`, `UpdateCustomer` (phone normalised, a phone of another customer and a malformed email are refused). Visits come through the `CustomerVisits` port, so customer code does not import orders. Vehicles are registered for an existing customer with `RegisterVehicle` (`com.twister.workflow.vehicle`).
- Price list (`com.twister.workflow.reference`): `ListServiceTypes` (words in the name or description), `AddServiceType`, `ChangeServiceType` (name required and unique ignoring case, price required as `Money`); results are flat `ServiceTypeRow`s. Spares (`com.twister.workflow.stock`): `ListSpares` (words in the name, type, brand, model or SKU), `AddSpare`, `ChangeSpare` (name unique ignoring case, price required, stock quantity not negative; details the form does not show stay), `ListSpareChoices`, `AddSpareType`, `AddSpareBrand`; results are `SpareRow`s and `SpareChoice`s. Names are compared and searched in Java (`workflow.shared.Names`), because SQLite folds only ASCII case. The stock quantity is edited directly; goods-in and write-offs are still to come.
- Every order use case checks a `Permission` through the `AccessPolicy` port (`RolePermissions`) before it loads the order or, on acceptance, looks up the customer and the subject. Reading orders needs `ORDER_VIEW` (every role). Customer and vehicle-registration use cases check `CUSTOMER_VIEW` (every role) or `CUSTOMER_MANAGE` the same way. Price list and spare use cases check `REFERENCES_VIEW` (every role) or `REFERENCES_MANAGE` (owner only). Front desk: accept and move the due date (`ORDER_ACCEPT`), approve the estimate, cancel, hand over, register and change customers and vehicles, look up prices and spares. Mechanic: diagnosis, work items and the estimate, close without repair, work item status, find customers, look up prices and spares. Owner: everything, and alone manages the staff, the price list and the spares; the staff (`com.twister.workflow.access`: list, create, update, reset PIN, deactivate, reactivate; one active owner must remain, an owner cannot change their own roles or deactivate themselves).
- Sign-in (`SignIn`, `SignInChoices`, `SetUpFirstOwner` while there are no accounts, `ChangeOwnPin`): PINs are BCrypt hashes; five wrong PINs lock that person for a minute (in memory). The desktop's `DesktopSession` is the `CurrentActor`; it locks after `twister.access.idle-lock` (10 minutes) without input.

## Known gaps

No payment or invoice (handover does not check payment yet), no approval of extra work found during repair, no recovery of a forgotten owner PIN, spares are not linked to vehicle types.

## Vertical boundary

Vehicle-specific code lives in `...domain.vehicle`; the vehicle type (bike, kick scooter, e-scooter) is reference data. Order, work item, state machine, stock and billing code and their use cases must not import that package (ArchUnit test); vehicle use cases live in their own `vehicle` packages; the order refers to the vehicle only by `SubjectId`. No generic asset abstraction until a different vertical exists. See ADR 0005.

## Vocabulary

| Term | Meaning |
|---|---|
| Front desk | Person who accepts and hands over vehicles, takes payment |
| Mechanic | Person who diagnoses and repairs |
| Work item | One job on an order: a service plus parts |
| Estimate | Proposed work items and price after diagnosis, needs customer approval |
| Service book | Repair history of one vehicle |
| Vehicle | A bike, kick scooter or e-scooter brought for repair; its type is reference data |
