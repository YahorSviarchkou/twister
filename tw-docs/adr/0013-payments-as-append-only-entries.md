# 0013. Record payments as append-only entries on the order

- **Status:** Accepted
- **Date:** 2027-01-01
- **Deciders:** project owner (deposits and several payments, a debt needs a reason and does not block); the other rules drafted while implementing #231

## Context

The workshop has to know for every order what was paid, how, and what is still due. Customers leave a deposit, pay in parts, and sometimes take the vehicle and pay later. Mistakes and refunds happen, and a changed or deleted row would hide them. Twister is no cash register: certified equipment prints the fiscal receipt.

## Decision

- **Entries.** An order has a list of payment entries: kind, amount, method (cash, card, transfer), who and when, and optionally the number of the external fiscal receipt and a note. Entries are only added, never changed or deleted.
- **Corrections.** A mistake or a refund is an entry of its own kind, `CORRECTION`, with a positive amount (ADR 0012) and a reason. No more can be taken back than was paid.
- **Balance.** Charged is the active work plus the diagnosis fee; paid is the payments minus the corrections. The order owes the difference, or is overpaid by it. It is computed, never stored.
- **When.** Entries are taken in every status: a deposit at the intake, a late payment after the handover, a refund after a cancellation.
- **Handover.** The handover records what the customer pays at that moment in the same step. If something is still owed, it asks for a reason, which the order's history keeps, and does not block.
- **The balance in sight.** A payment, a correction and a handover name the version of the order the user saw. If the order changed meanwhile, the window shows the new balance first, and the amount already entered stays, because the money may be in the till. That also keeps one payment from being entered twice.
- **Finding debts.** The board has a filter for handed-over orders with a debt.
- **Permissions.** `ORDER_TAKE_PAYMENT` for the front desk and the owner. Handing over needs only `ORDER_HAND_OVER`, which includes the payment taken then.

## Options considered

- **Entries on the order aggregate** (chosen): the balance, the handover rule and the entries change in one transaction under one version.
- **A payment aggregate of its own**: fits payments over several orders. Rejected: nobody pays that way in the first version, and the handover rule would span two aggregates.
- **A paid flag on the order**: the least work. Rejected: no deposits, no parts, no trace of a mistake.
- **Block the handover until paid**: no debts. Rejected by the owner: a workshop lets regular customers pay later.

## Consequences

- Orders handed over before this version have no entries, so they show as owed until somebody records their payment. No workshop uses the app yet, so there is no migration for them.
- A fiscal plugin can later add the receipt number by itself; until then the front desk types it.
- Day totals, a cash book and invoices are not part of this.
