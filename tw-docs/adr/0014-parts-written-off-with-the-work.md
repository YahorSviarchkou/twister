# 0014. Write parts off in the step that finishes the work

- **Status:** Accepted
- **Date:** 2027-01-02
- **Deciders:** project owner (parts leave the stock when the work is finished and come back when it is reopened; a shortage warns and never blocks); the other rules drafted while implementing #248

## Context

Until now the stock of a spare was the last count by hand, and repairs did not touch it. After a day of work the number was wrong, so nobody could tell what to order. Since #230 finished work can be taken back, which has to return its parts.

## Decision

- **When.** Finishing a work item takes its parts off the stock. Reopening it puts them back. Cancelled work took nothing. Work that was done before its order was cancelled keeps its parts: they are in the vehicle.
- **One transaction.** The use case that moves the work item changes the stock itself, through `PartsStock`. Order and stock are stored together or not at all. This is not a side effect in the sense of the architecture rules, so no listener after the commit does it: a failure there would leave a finished repair whose parts nobody took off.
- **Shortage.** The stock never goes below zero. Work that used more than there was takes what there is, the movement keeps how many were missing, and the mechanic is told once, with the order, the spare, the pieces used and the stock. The work is finished all the same.
- **Movements.** Each write-off and return is a row of `stock_movements`: the spare, the work item (and through it the order), the change, the missing pieces, who and when. Rows are only added.
- **What comes back.** Reopening returns what the movements of that work item say it took, not what its part lines say. Pieces that were missing do not appear from nowhere, and work finished before this version returns nothing.
- **Counts by the owner.** The edit window sends a count only if the owner entered one, with the stock they saw. If the owner left the number alone, the current stock stays, whatever repairs did meanwhile. If they entered a new number and a repair changed the stock in between, the window asks to check the shelf and save again.

## Options considered

- **In the step that finishes the work** (chosen).
- **After the commit, by a listener of `WorkItemStatusChanged`**: keeps order code free of the stock. Rejected: the two can drift apart, and the shortage would have to find its way back to the person who finished the work.
- **When the part is added, or at the handover**: rejected by the owner. At the estimate the part is still on the shelf, and at the handover it has been gone for days.
- **Let the stock go negative**: nothing to remember about missing pieces. Rejected: a stock of −2 only says that the count was wrong, and the next count replaces it anyway.

## Consequences

- Parts of work in progress are still in the stock although the mechanic may have taken them from the shelf. Who counts has to include them, see the [workshop guide](../workshop-guide.md).
- Work finished before this version has no movements: reopened and finished again, it takes its parts off the stock. No workshop uses the app yet, so there is no migration for it.
- A workshop that never counts its spares gets the warning each time it finishes work with parts.
- The movements do not add up to the stock: counts by the owner are not recorded as movements. Goods-in, a count with its own record and a screen for the movements are still to come.
- Order use cases may call the stock package; the stock package knows no order use cases.
