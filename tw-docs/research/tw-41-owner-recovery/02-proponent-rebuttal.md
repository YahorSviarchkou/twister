# TW-41 owner recovery: proponent rebuttal (round 2)

I read the security skeptic, pragmatist and industry researcher papers. The core of the owner's idea holds up in all three: a paper code per owner, typed back at creation, regenerated after a PIN re-entry, and a reminder that the sheet exists. Several of my details do not hold up, and I change them below.

## 1. What I concede, and how the design changes

**Code format: digits, not Crockford Base32.** The pragmatist and the researcher are right. A Russian workshop switches keyboard layouts all day, and a Latin-letter code typed in the RU layout produces Cyrillic. My fix, mapping keys by position, depended on an unverified JavaFX assumption. It also clashes with the look-alike mapping (Cyrillic `С` stands for Latin `C` both visually and by key, but Cyrillic `А` is visually `A` and sits on the `F` key). Digits remove the problem entirely and reuse the numpad the PIN already uses. New format:

```
48213 90577 31046 77290 15583
```

- 5 groups, each with 4 random digits and 1 check digit. That is 20 random digits = **66.4 bits**, above NIST's 64-bit floor [1], and 25 digits to type.
- The check digit uses the **Damm algorithm**. It detects every single-digit error and every swap of two neighbours [2]. Luhn misses the `09`↔`90` swap [3]. This is the same idea as BitLocker's per-group mod-11 check (researcher, S20).
- Spaces and hyphens are ignored on input. A wrong group is reported by its position and never counts as a failed guess.

**The periodic check no longer asks for the code by default.** The skeptic's "drawer problem" is the strongest argument in round 1. A check that makes the owner type the paper code pulls the sheet to the PC. Signal rehearses a *memorized* PIN, and my own paper already said the analogy breaks for paper. So the default reminder becomes "Your recovery sheet No. 2 (issued 10 Dec 2026) — do you know where it is? [Yes] [No, make a new one]". I keep **Check my code** as an action the owner starts in Settings, never as a prompt.

**The sheet ID is not derived from the code.** I take the skeptic's sheet ID, but drop the fingerprint derived from the code. A sheet number plus a random 4-character label stored next to the hash leaks nothing about the code and works just as well for matching.

**Smaller additions I accept:**
- Recovery works only on the desktop console. It is never reachable through the ADR 0006 LAN server.
- Deactivating a staff member prompts the owner: "Might they have seen your sheet? Make a new one."
- The regeneration banner names the invalidated sheet.
- "Show the code again" exists only inside the creation dialog, before the code is confirmed. It is never stored, so nothing can show it later.

**SMS is dropped as a recovery channel.** The sender-name fees the pragmatist found (about 7,500 ₽ a month across MTS, MegaFon and Beeline) and NIST's "restricted" status settle it.

## 2. What I still defend

**At least 64 bits, against the pragmatist's 16 digits (about 50 bits).** The skeptic named the one place where bits matter: a read-only copy, such as a USB backup or a file sent to support. A code cracked from that copy stays valid after the owner changes the PIN. 64 bits costs four more digits and meets the only published anchor [1]. 50 bits would need a written deviation from NIST, and four digits are not worth one.

**Regeneration behind a PIN re-entry.** The skeptic says this only adds "silent invalidation" by someone who has watched the PIN. The re-entry defends against a different attacker: the colleague who sits down at an owner session left open (the idle lock is 10 minutes). Silent invalidation is answered by the mandatory banner for all owners, which the skeptic also demands. Both safeguards stay.

**The reminder belongs in #41, not in a follow-up.** Existing installations need a "create your sheet" prompt at the next owner sign-in anyway (all four papers agree). The reminder reuses that dialog and one date column. It is about half a day of work, and it is the third of the owner's three requests.

**Email in the cloud phase may recover, not only notify.** The skeptic would allow email only to notify. A small workshop with one owner, no sheet and no second owner then depends entirely on support, and that fails across time zones and at scale. Email recovery is acceptable with four guards:
1. A **72-hour waiting period**, as in Bitwarden's emergency access, where the owner can deny during the wait [4].
2. A notice to every owner in the app and to every registered address at the start of the wait.
3. Any owner who signs in with a PIN during the wait cancels it.
4. Changing the recovery address needs the PIN and a code sent to the new address. It then takes 7 days to take effect, and the old address is notified (NIST §4.1.2.1 via the skeptic).

This answers the shared-mailbox case: a front desk that reads the mailbox has to keep the owner from signing in for three days. The setup screen also asks for a personal address. I cannot enforce that, and I record it as a residual risk.

## 3. The last line before the cloud phase

I side with the pragmatist's order and against shipping `--recover-owner` as a documented feature.

- **#41: a support runbook.** For the first workshop we know the owner personally. Support connects remotely and runs a reset script that is *not shipped* with the app. That costs about half a day.
- **Before the second workshop we don't know personally: signed challenge–response.** The app shows the installation ID, a nonce and the purpose. Support checks the caller's identity and returns a signature that resets the PIN of that one named owner, once, with the usual banner. Sophos and Check Point run this model [researcher S35, S37]. Its risks are a vendor key that works for every installation and support staff who can be talked into resetting. They are mitigated by keeping the key offline, binding each response to one installation and one nonce, and giving support a written identity-check procedure.
- **Against `--recover-owner`.** The skeptic and the pragmatist both expect one shared Windows account, and on it everyone is an administrator. UAC elevation is then a click, not a barrier. A documented flag turns "only someone with file-editing skills" into "anyone who searches the manual", which makes the paper code moot against exactly the colleague it is meant to stop. It adds no power, but it adds discoverability. That is the difference that matters.

## 4. Open disputes

| Dispute | My position | Others |
|---|---|---|
| Code length | 20 random + 5 Damm digits (66 bits) | Pragmatist 15+1 digits (~50 bits). Researcher's candidate A matches mine |
| Periodic check | A sheet-ID reminder at 30 days, then every 180 days, with optional self-started typing. In #41 | Skeptic: no typing ever. Pragmatist: typing, as a follow-up |
| Last line now | Runbook now, challenge–response before workshop 2, no shipped flag | Skeptic: `--recover-owner` with elevation |
| Cloud email | Recover, with a 72-hour wait, cancellation and notices | Skeptic: notify only |
| Who decides | The owner should pick in the ADR 0010 amendment, between digit length and whether the cloud email may recover | — |

## Sources

1. NIST SP 800-63B-4 §4.2.1.1. https://pages.nist.gov/800-63-4/sp800-63b/events/
2. Damm algorithm. https://en.wikipedia.org/wiki/Damm_algorithm
3. Luhn algorithm, weaknesses. https://en.wikipedia.org/wiki/Luhn_algorithm
4. Bitwarden, Emergency Access (wait time, deny). https://bitwarden.com/help/emergency-access/
