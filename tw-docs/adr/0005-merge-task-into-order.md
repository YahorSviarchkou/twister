# 0005. Merge repair task into the order: two state machines

- **Status:** Accepted
- **Date:** 2026-11-21
- **Deciders:** project owner (accepted 2026-11-22)
- **Amended:** 2026-12-05 by the owner, while implementing #10:
  - an order can no longer be cancelled once Ready (the state diagram never allowed it);
  - a work item may go back from In progress to Waiting for parts;
  - a declined estimate cancels the order, with the reason recorded (changed in #229, below);
  - the order's Waiting for parts, In progress and Ready transitions are derived from its work items inside the aggregate, not fired by users;
  - an order whose items are all cancelled during repair becomes Ready;
  - work items are added only during Diagnosis; approving extra work found later is a separate issue (amended in TW-34);
  - an estimate strictly below the configured threshold is approved automatically;
  - handover does not check payment yet; that comes with a later payment issue;
  - money is stored as integer minor units without a currency for now (open question 7a is postponed).
- **Amended:** 2027-01-01 by the owner, while implementing #229: a declined estimate no longer cancels the order. "Close without repair" from Approval cancels the items, keeps the diagnosis fee and makes the order Ready, with the reason recorded, so that the vehicle stays visible until it is handed back.

## Context

The domain has three state machines: `RepairOrder`, `RepairTask` and `RepairTaskItem`. A task is always one-to-one with its order. The orchestrator keeps them in sync with cascades, and three of the five cascades fail on real data (see [codebase analysis](../notes/2026-11-15-codebase-analysis.md)). The UI design had to split the "Accepted" order column by task status, which shows that order and task are one process.

## Decision

We will remove `RepairTask` as a separate stateful entity and keep two state machines:

- **Order:** Accepted → Diagnosis → Approval → In progress ⇄ Waiting for parts → Ready → Handed over; Cancelled from any state before Ready; Diagnosis → Ready for "no repair needed" and Approval → Ready for a declined estimate, both with only the diagnosis charged.
- **Work item:** Created → (Waiting for parts) → In progress → Done; In progress → Waiting for parts when a part turns out to be missing during the work; Cancelled.

The order becomes Ready when all non-cancelled work items are Done. See the [order state diagram](../diagrams/state-order.mmd) and [work item state diagram](../diagrams/state-work-item.mmd).

## Vertical boundary

The current vertical is personal light vehicles: workshops repair bikes, kick scooters and e-scooters. Twister may later serve other kinds of repair shops (cars, electronics). We do not build for that now; we only keep one boundary so that it stays possible:

- Vehicle-specific concepts (the vehicle and its attributes, the intake checklist, seasonal reminders) live in one package, `...domain.vehicle`. The vehicle type (bike, kick scooter, e-scooter) is reference data, like `TransportType` today: a new type is a record, not new code.
- Order, work item, state machine, stock and billing code, including their use cases, must not import that package. Vehicle use cases (register a vehicle, service book) live in their own `vehicle` packages, which may depend on the order. One ArchUnit test enforces this.
- The order refers to the repaired vehicle only by id (`SubjectId`), never by type.
- No new modules, no generic `Asset` abstraction, no custom fields or vertical-specific statuses until a different vertical is actually needed. When it is, the `vehicle` package is extracted into a module and the extension points are designed from the real requirements.

## Consequences

- Cascades 1–4 disappear. The order derives Waiting for parts, In progress and Ready from the latest status of each of its items, inside the aggregate.
- New concepts: estimate approval (who, how, threshold), spare quantity per work item, diagnostic report.
- Persistence: drop `repair_tasks` and its status history; move items to `order_id`.

## Amendment (TW-34)

`AddWorkItem` adds estimate items during Diagnosis. `ProposeExtraWork` is the
use case for extra work discovered while an order is In progress or Waiting for
parts. The item starts as Proposed. The customer approves or declines each proposal
separately. The workshop's no-call threshold applies to that item's labour
and parts total. A total strictly below the threshold is approved
automatically. Approval moves the item to Created and records the amount,
channel, customer approver where applicable, staff member and time separately
from the original estimate approval. A decline moves the item to Declined.
Staff can withdraw a proposal by cancelling the item.

Pending proposals block readiness and contribute nothing to the estimate
total. An order becomes Ready when all active items are done and all
proposals have been resolved. The order waits for parts when it has at least
one open item and all open items are waiting for parts. Cancelling the order
also cancels its pending proposals.

Once the last item is done and no proposal is pending, the order becomes
Ready. Extra work found after that point cannot be proposed.
