# 0012. Keep one currency per installation and amounts without one

- **Status:** Accepted
- **Date:** 2027-01-01
- **Amended:** 2027-01-02 while implementing #232: the workshop setting exists
- **Deciders:** project owner (one currency per installation); the other rules drafted while implementing #35

## Context

ADR 0009 stores money as integer minor units and leaves the currency open. Payments (#231) and the document for the completed work (#232) need to know what an amount means, how it is rounded and how a refund is written down. A workshop prices its work and takes money in one currency. All currencies of the CIS countries, the US dollar, the euro and the pound have two decimals in ISO 4217.

## Decision

- **Currency.** An installation has exactly one currency, and every amount is in it. `Money` and the stored amounts do not carry it. It is a workshop setting (`Workshop.currency`), named on the work receipt (#232). Until the owner chooses one the receipt prints without a currency and the preview says so: guessing it from the computer could put a wrong one on paper.
- **Changing it.** The setting names the currency and never converts: amounts stay the numbers they are. A redenomination or a move to another currency would be a migration of its own.
- **Decimals.** Always two: `Money.DECIMALS`. Only currencies with two decimals can be chosen, so not the yen (none) or the Kuwaiti dinar (three).
- **Rounding.** Nothing is rounded today: amounts are added and multiplied by whole quantities, and a typed amount with more than two decimals is refused. The first feature that needs a percentage rounds half up to the minor unit, once per line, so that the lines add up to the total.
- **Sign.** `Money` is never negative. What can go either way names its direction: a refund or a correction is an entry of its own kind with a positive amount, and a balance says whether it is owed or overpaid.

## Options considered

- **One currency per installation** (chosen): no mixed sums, nothing to choose at each amount. A workshop that takes two currencies writes down the amount in its own.
- **A currency on every amount**: open for several currencies. Rejected: every sum, filter and total needs a rule for mixed currencies and exchange rates, and no workshop has asked for it.
- **Decimals per currency**: open for all currencies. Rejected: the stored integers would change their meaning with a setting.

## Consequences

- Payments can be built without touching the stored prices and estimates.
- The screens show amounts as plain numbers; only documents for the customer name the currency, by its ISO code, which every font can print.
- Several currencies, or one without two decimals, need a new ADR and a migration.
