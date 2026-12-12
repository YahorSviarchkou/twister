# Owner access recovery: the pragmatist's rebuttal (TW-41, round 2)

Responds to 01-proponent, 01-security-skeptic and 01-industry-researcher.

## 1. What I concede, and how my plan changes

**The code needs at least 64 bits, so 16 digits is not enough.** The skeptic named the one case where the extra bits matter. A read-only copy of the database can leak: a backup on a USB stick, or a file sent to support. A code cracked from that copy stays valid after the owner changes their PIN. My 16 digits give about 50 bits, below the NIST floor of 64 ([SP 800-63B-4 §4.2.1.1](https://pages.nist.gov/800-63-4/sp800-63b/events/)). I take the researcher's candidate A instead: **20 random digits (66 bits) in five groups of four, each group followed by one check digit, 25 digits typed** (`48213-90577-31046-77290-15583`).

- I use the Damm algorithm for the check digit. It catches every single-digit error and every swap of two adjacent digits, and it needs no non-digit check symbol ([Damm algorithm](https://en.wikipedia.org/wiki/Damm_algorithm)).
- BitLocker shows that a long code of digits only works for a mass audience: 48 digits.

**The scheduled check must not ask for the code.** The skeptic's argument changed my mind. The check would bring the sheet to the shared PC and have the owner type the most powerful secret in the workshop in front of the very colleagues it protects against. After a few rounds the sheet lives in the drawer. Signal is the wrong comparison: Signal rehearses a secret people memorise, ours is a secret on paper. I drop typing from the scheduled prompt.

**Regenerating the code is an event like recovery.** The skeptic's "silent invalidation" case is real: a colleague who has watched the owner type the PIN regenerates the code and throws the new sheet away. So both regeneration and recovery write an access event and show a banner to **every** owner, which they must acknowledge. My round-1 plan covered only recovery.

**The signed challenge–response is dropped.** The skeptic and the researcher both point out that a vendor signing key is a master key for every installation, and that support becomes a target for social engineering. Once the administrator break-glass step exists (section 2), challenge–response adds very little. Its only gain would be stopping an employee who lacks Windows administrator rights, but on a shared account that employee can edit SQLite anyway. That saves 2–3 days.

**Recovery is accepted only at the desktop PC.** It is never reachable through the ADR 0006 LAN server or a web UI. When an owner is deactivated, their code is deleted.

## 2. What I still defend

**Digits, not Base32 (against the proponent).** The proponent's 80-bit Crockford code needs extra work that digits do not:

- Mapping Cyrillic to Latin by physical key position, with an unchecked assumption about how JavaFX reports key codes under the RU layout.
- Lookalike pairs that remain in handwriting: 5/S, 2/Z, 8/B, 6/G.
- Support calls where someone dictates "К… no, the Latin one".

Digits cost five more keystrokes, on a screen used perhaps once a season. 80 bits buys nothing over 66, given that file access already beats the PIN.

**A non-secret reminder, made simpler than the skeptic's.** I keep a rare reminder, but it asks nothing secret. I would not derive a fingerprint from the code: it is extra crypto and leaks a few bits for no gain. The proponent's **sheet number and issue date** do the same job ("Your sheet is No. 2 from 10 Dec 2026. Do you know where it is? [Yes] [No, print a new one]"), and they come from no secret at all. The schedule fits the workshop's year:

- 30 days after the code is created.
- Then every 180 days.
- At the first owner sign-in after 30 or more days with no owner sign-in, which is the start of the season after winter. That is when sheets go missing.

Typing the code remains possible only when the owner chooses "Check my code" in Settings.

**The last line before the cloud: the skeptic's break-glass, run by the owner or by us on their behalf.** The skeptic's `--recover-owner` step, which needs administrator elevation and leaves a trace, is the right *mechanism*. It replaces the reset script in my runbook. I defend the *support runbook* around it:

- The first workshop's owner will not open an administrator prompt. They will call us.
- Support then connects by remote desktop with the owner's consent and runs the same step under the PC's own administrator rights.
- That gives the vendor no power it lacks today: we hold no secret, no master code and no account database. So it does not fall under the skeptic's "vendor support able to reset an owner".

The skeptic should also accept a fact about the PCs workshops actually run. On Windows Home the first account is an administrator, and for administrators UAC defaults to a *consent* prompt, a single "Yes" click, rather than a request for credentials ([Microsoft Learn, UAC](https://learn.microsoft.com/windows/security/application-security/application-control/user-account-control/how-it-works); [elevation prompt policy](https://learn.microsoft.com/en-us/windows/device-security/security-policy-settings/user-account-control-behavior-of-the-elevation-prompt-for-administrators-in-admin-approval-mode)). On the typical shared PC, elevation is therefore a speed bump, not a barrier. **The trace (event plus banner) is the real safeguard.** The flag should appear in the support runbook, not in the in-app help.

**Cut the proponent's extras from #41:**

- A persisted, doubling lockout. At 66 bits, the existing in-memory limit of 5 tries a minute already makes online guessing hopeless.
- Keeping retired hashes so the app can say "this is sheet 1". The sheet number on the reminder covers it.
- "Save as PDF", which contradicts the proponent's own warning not to keep the code on the PC.
- The handwritten grid.

Each is small, but together they add about two days.

## 3. Open disputes and updated estimates

| Dispute | Positions | My recommendation |
|---|---|---|
| Code format | 16 digits (mine, withdrawn); 20+5 digits (researcher, me); 80-bit Base32 with Cyrillic mapping (proponent) | 20+5 digits with Damm. Base32 costs +1 day for the mapping and its tests. Owner decides |
| Periodic check | Typing the code (proponent); a non-secret sheet ID (skeptic); optional typing (researcher) | Sheet number and date only; typing only from Settings |
| Last line before the cloud | Signed challenge–response (mine, withdrawn); `--recover-owner` with elevation (skeptic) | `--recover-owner` plus a support runbook (remote session, owner's consent). Open: is support running it "vendor reset"? I say no |
| Email in the cloud phase | Recover with a 72 h wait (proponent); notify only (skeptic) | **Notify first, recover later.** Notification to a verified *personal* address is cheap and meets NIST §4.2.3 through an independent channel. Email recovery comes only when the cloud owner account exists (the Square/Loyverse pattern), with a waiting period, notices to all owners, and an address change confirmed from the old address. The skeptic's shared-mailbox risk is real, so the address must be personal and verified |
| SMS | Everyone defers it | Never for recovery |

Updated effort for #41:

| Piece | Days |
|---|---|
| Generator (20+5 digits, Damm), BCrypt storage, printed sheet with number and date, typed confirmation at setup | 1.5 |
| "Forgot PIN" on the owner tile: code entry, new PIN, code used up and a new one issued and confirmed | 1.5 |
| Access events and an acknowledged banner for all owners (recovery, regeneration, break-glass) | 1 |
| Regeneration after PIN re-entry, prompt on existing installations, code deleted on deactivation | 1 |
| `--recover-owner` with an elevation check, plus the support runbook | 1–1.5 |
| Sheet reminder (non-secret) | 0.5 |
| ADR 0010 amendment | 0.5 |
| **Total** | **about 7–7.5** |

Cloud phase, on top of the relay and the per-country data setup from my round-1 paper: email notification 3–5 days, then email recovery with a waiting period another 3–4 days, plus legal review.

## Sources (new)

- Damm algorithm: https://en.wikipedia.org/wiki/Damm_algorithm
- Microsoft Learn, how UAC works: https://learn.microsoft.com/windows/security/application-security/application-control/user-account-control/how-it-works
- Microsoft Learn, elevation prompt behaviour for administrators: https://learn.microsoft.com/en-us/windows/device-security/security-policy-settings/user-account-control-behavior-of-the-elevation-prompt-for-administrators-in-admin-approval-mode
- NIST SP 800-63B-4 §4.2 (account recovery): https://pages.nist.gov/800-63-4/sp800-63b/events/
