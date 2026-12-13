# Owner access recovery: moderator's synthesis (TW-41)

This is an intermediate research record. See the [owner's agreed plan](04-plan.md) and [ADR 0010](../../adr/0010-users-roles-and-pin-sign-in.md) for the decision and implementation.

Inputs: `00-brief.md`, four position papers (`01-*`), four rebuttals (`02-*`). Where the fact-check (`02-industry-researcher-rebuttal.md`) corrects a paper, its correction is used.

## 1. The question and the owner's starting idea

If the only owner forgets the PIN, nobody can manage staff any more, and ADR 0010 offers no way back. The owner proposed a paper recovery code, email (maybe SMS) as the very last line, and an occasional prompt to type the code back, with regeneration after re-entering the PIN.

## 2. Consensus

All four participants accept these rules after round 2.

1. **Format: 25 digits**, five groups of 5: 4 random digits plus 1 Damm check digit per group, e.g. `48213-90577-31046-77290-15583`. That gives 20 random digits, about **66.4 bits**, above the NIST 64-bit floor (SP 800-63B-4 §4.2.1.1). Digits sit on the same keys in the Russian and English layouts and on the numpad the PIN already uses. Damm catches every single-digit error and every swap of two neighbours. Luhn misses `09`↔`90`. Origin: the researcher's candidate A. The proponent conceded Crockford Base32, the pragmatist conceded 16 digits.
2. **Input:** spaces and hyphens are ignored, and the main-row and numpad digits are both accepted. A group that fails its check is reported by position and does not count as a failed guess. The skeptic adds a 10-entry table for the Kazakh layout, which puts letters on the number row. Nobody objected.
3. **Storage:** a BCrypt hash with the existing `{bcrypt}` encoder, never the plain code. The code can be shown again only on the creation screen, before it is confirmed, and is gone once the owner leaves that screen. Nothing beyond 64 bits and BCrypt is needed (no pepper, no Argon2 tuning).
4. **Confirmation:** the owner types the full code back once at creation.
5. **One code per owner, single use:** recovery uses up the code and issues a new one, which must be confirmed (NIST §4.2.1.1).
6. **Scope of recovery:** the code resets only the PIN of the owner it belongs to. It creates no accounts and changes no roles.
7. **Visibility, not prevention:** every recovery, regeneration and support reset writes an access event. **Every** owner then sees a banner at their next sign-in and must acknowledge it. The banner names the owner, the time and the sheet that is no longer valid. This is the offline form of the NIST §4.2.3 notification. All four sides accept that the sheet will end up in the drawer sometimes.
8. **Regeneration:** only the code's owner can regenerate it, while signed in and after re-entering the PIN. The old code dies at once and the sheet number goes up. The skeptic's "silent invalidation" case is covered by item 7.
9. **Console only:** recovery is never reachable through the ADR 0006 LAN server or a future web UI.
10. **Staff changes:** deactivating an owner deletes their code. Deactivating anyone prompts: "Might they have seen your sheet? Make a new one."
11. **Sheet:** a printed page with the workshop name, the owner, the issue date, the sheet number, the code, three recovery steps and "keep it at home, not at this PC". Without a printer, the screen itself serves as the sheet.
12. **Existing installations:** at their next sign-in, owners without a code get the creation dialog.
13. **Periodic reminder:** it never *requires* typing the code. It shows a non-secret sheet ID (number and issue date, not derived from the code). It comes 30 days after creation and then every 180 days, only right after an owner signs in with the PIN. It ships in #41, which the pragmatist now accepts (0.5 days).
14. **Second owner** stays the first and cheapest line. The precedent is Windows' "another administrator can reset" (see the corrections).
15. **Support runbook for the first workshop:** we know the owner personally. Support connects remotely with the owner's consent and resets the PIN, and the reset leaves the same event and banner.
16. **SMS is never a recovery channel.** NIST classes it as restricted, SIM swap is well documented, and sender-name fees are about 10,000 ₽ a month in Russia.
17. **Email is out of #41 and out of the MVP.** It needs a relay we host, a sending domain with SPF, DKIM and DMARC, and per-country data handling (152-FZ, KZ 94-V, BY 99-Z, GDPR).
18. **There is no vendor master code and no `--recover-owner` flag in the in-app help.**

## 3. Remaining disputes

### (a) Last line of defence before the cloud phase

Positions crossed in round 2:

| Participant | Round 1 | Round 2 |
|---|---|---|
| Skeptic | `--recover-owner` with UAC elevation, no vendor reset | Withdrew the public flag. Accepts signed challenge–response under five conditions: bound to installation, nonce, owner ID and ≤24 h expiry; callback to the number recorded at onboarding; offline key with key ID; same banner; owner can opt out |
| Pragmatist | Runbook now, challenge–response before workshop 2 | Dropped challenge–response (vendor key is a master key). Adopted `--recover-owner`, listed in the runbook, not in-app |
| Proponent | Runbook as follow-up | Runbook now, challenge–response before workshop 2, no shipped flag |

Facts that bear on it: on Windows Home the first account is an administrator, and UAC asks it for one-click consent, not credentials (Microsoft Learn, cited by the pragmatist). Support-assisted reset is the industry norm (Lightspeed, Tekmetric, Ascend), and no surveyed vendor refuses it. No vendor ships an elevated reset command. A signature does not check who is calling.

**Recommendation:** in #41, a support runbook plus a reset script that is **not shipped** with the app. It runs only with the app stopped, backs up the database and writes the access event. A flag inside the shipped jar is discoverable by anyone, and on a shared admin account elevation stops nobody, so it gives a colleague the takeover the paper code is meant to make visible. The unshipped script does the same job for support without that exposure. Challenge–response, with all five of the skeptic's conditions, becomes a follow-up that must be done before the first workshop we do not know personally.

### (b) Periodic check details

- **Sheet ID:** the pragmatist wants number and date only. The proponent adds a random 4-character label stored next to the hash. The skeptic first wanted a fingerprint derived from the code. *Recommendation:* number and date only. They need no extra column and no crypto.
- **Intervals:** 30 then 180 days is agreed. The pragmatist adds a "season start" trigger: the first owner sign-in after 30 or more days with no owner sign-in. *Recommendation:* accept it, but never more than once in 30 days. That is when sheets go missing.
- **"Sheet at home":** the proponent proposed a 3-day snooze, at most 3 times, then a banner. The skeptic answers that this punishes keeping the sheet at home. *Recommendation:* the skeptic is right. "Yes, I know where it is" is a final answer and reschedules the next check. No escalation.
- **Optional typing:** the skeptic and the researcher allow a "Check now" action in the prompt, never the default. The proponent and the pragmatist want it in Settings only. *Recommendation:* a secondary "Check my code" link in the prompt opens the same check as in Settings. The strictest participant accepts it, it keeps the owner's idea, and it costs nothing extra.
- **Off switch:** the proponent and the researcher want one, and nobody objects. 24% of Signal users turned the reminders off. *Recommendation:* add a Settings toggle, on by default.

### (c) Email in the cloud phase: recovery with a delay, or notify only

The proponent wants recovery after a 72-hour wait, cancelled by any owner PIN sign-in, with a 7-day delay on address changes. The skeptic moved from notify-only to recovery, but only if the pending recovery shows on the PC's sign-in screen with a "Cancel with owner PIN" button. The pragmatist wants to stage it: notify first, recover later, and only to a verified personal address. The fact-check: every POS that has a cloud recovers by email, notify-only has no POS precedent, and Bitwarden's wait and Apple's opt-out are the safeguards with precedent.

**Recommendation:** record the direction now and decide the details in the cloud-phase ADR. Notification comes first. Recovery follows later, with a 72-hour delay that is visible and cancellable on the PC, notices to every owner, an address change that needs the PIN and waits 7 days with a notice to the old address, a warning against shared mailboxes, and an Apple-style opt-out. The sides are now close, and none of this is built before a cloud exists.

### (d) Lockout for wrong recovery codes

The proponent wants a persisted 15-minute lock that doubles each time. The skeptic wants it capped at about one hour, because OWASP warns about lockouts an attacker can trigger. The pragmatist says the in-memory limit of 5 tries a minute is enough at 66 bits. Fact: NIST §3.2.2 allows at most 100 consecutive failures, and an in-memory counter resets each time the app restarts.

**Recommendation:** a persisted counter of consecutive well-formed failures. After 5 failures, lock for 1 minute, growing up to a cap of 1 hour. It is one column and about a quarter of a day. It lets the ADR honestly claim NIST conformance, and the cap stops a colleague from blocking the owner for days.

### (e) Scope cuts proposed by the pragmatist

The pragmatist proposes cutting the persisted doubling lockout (settled in (d)), retired hashes kept for "this is sheet 1", "Save as PDF" and the handwritten grid. *Recommendation:* cut all of them. A PDF contradicts "not on this PC". The sheet number on the reminder covers the retired-sheet case. The grid is a nicety.

## 4. How the owner's idea changed

- **Paper code: kept, and made concrete.** It is 25 digits instead of an open format, so the Russian keyboard layout cannot break it. It is single use and replaced after each recovery. Each use is shown to every owner.
- **Email and SMS as the last line: changed and postponed.** SMS is dropped for good: it is costly, weak against SIM swap and restricted by NIST. Email moves to the cloud phase, first to notify and later to recover behind a visible delay. Until then the last line is us: a support runbook now, and a signed unlock code before strangers become customers.
- **Periodic check: changed.** Typing the code on a schedule would bring the sheet to the shared PC, in front of the colleagues it guards against. The reminder now asks "Do you know where sheet No. 2 from 10 Dec is?". Typing stays an option, never a demand. Regeneration after the PIN is kept unchanged.

## 5. Proposed phasing

**#41 now:**

| Piece | Days |
|---|---|
| Generator, BCrypt storage, sheet, typed confirmation | 1.5 |
| "Forgot PIN" on owner tiles, capped persisted lockout, reissue | 1.75 |
| Access events and acknowledged banner | 1 |
| Regeneration after PIN, prompt for existing installations, deletion on deactivation | 1 |
| Reminder with sheet ID, toggle | 0.5 |
| Support runbook and unshipped reset script | 0.5 |
| ADR 0010 amendment | 0.5 |
| **Total** | **about 6.75** |

This is the pragmatist's 7–7.5 days, minus the `--recover-owner` flag (1–1.5 days), plus the lockout column. The adjustment is the moderator's estimate.

**Follow-up issues:**

- "Unlock an owner with a vendor-signed challenge code", before the first workshop we do not know personally, about 2–3 days.
- "Advise a separate Windows administrator account at first run".

**Cloud phase, in a new ADR:**

- "Notify owners by email about access recovery".
- "Recover owner access by email after a waiting period".
- Per-country data residency.

**The ADR 0010 amendment must:**

- replace "No recovery yet" with rules 1–13 and the lockout;
- add to the threat model that the code is a bearer token for `USERS_MANAGE`, that 64 bits protect against a read-only copy of the database, and that a sheet left at the PC is a residual risk handled by making its use visible;
- state that the last line before the cloud is support-assisted reset, that no shipped flag and no master code exist, that SMS is never used for recovery, and that email belongs to the cloud ADR;
- update the Consequences line about the unrecoverable owner.

## 6. Questions for the owner

1. **Code format?** Recommended: 25 digits (20 random + 5 Damm). Alternative: 80-bit Crockford Base32, which costs about 1 more day and carries the layout risk.
2. **Last line before the cloud?** Recommended: a runbook with an unshipped script now, and challenge–response as a follow-up. Alternative: ship `--recover-owner`.
3. **Who answers support calls for workshop 1, and with which remote tool?** Recommended: you, through a consented remote session. The runbook needs a named person.
4. **Reminder?** Recommended: sheet ID only, with an optional "Check my code" link and an off switch. Alternative: typing on schedule, as originally proposed.
5. **Cloud email direction?** Recommended: notify first, then recovery behind a visible 72-hour delay. Alternative: notify only.
6. **Drop SMS for recovery permanently?** Recommended: yes.
7. **Accept the lockout from (d) and the cuts from (e)?** Recommended: yes.

## 7. Corrected facts

- 16 digits with one check digit give 15 random digits, about 50 bits, which is **below** NIST's 64-bit floor.
- A second owner is not a NIST "recovery contact": a recovery contact only relays an issued code. The precedent is Windows' "another administrator".
- NIST dropped periodic password changes because users make predictable changes. The link to phishing habits is an inference.
- Signal's 12 h / 1 d / 3 d / 7 d / 14 d intervals come from 2020 press (9to5Mac), not Signal support. Nothing after 14 days is verified.
- Bailey et al.: **24%** disabled reminders (not 23%). Of those, 51% used a password manager and 24% found the reminders annoying. 76% verified when prompted. The study concerns a *memorized* PIN, and nobody found evidence for retyping a written code.
- SMS.ru sender names across four operators (Tele2 2,450 ₽ included) cost **about 10,000 ₽ a month**, not 7,500. One SMS costs 8.36–8.50 ₽.
- No vendor documents mapping Cyrillic to Latin by key position.
- Notify-only email has no POS precedent. Vendor-assisted reset is the industry norm, against the skeptic's round-1 "no vendor reset".
- The BitLocker helpdesk figure is an enterprise figure from about 2016, and its page now returns 404.
- The 2022–2023 SIM-swap figures come from secondary sources, and all fraud figures are US data.
- **Unverified, do not reuse as fact:**
  - Beeline KZ 13,000 ₸ (the cited page returns 404)
  - Belarus sender-ID registration time
  - "152-FZ cross-border rules changed again in 2026"
  - WhatsApp's weekly reminder
  - GitHub's `xxxxx-yyyyy`, Apple's grouping, Microsoft's 5×5 layout (Microsoft says "25-digit" although its code has letters)

## 8. Sources

- NIST SP 800-63B-4: https://pages.nist.gov/800-63-4/sp800-63b/events/ ; https://pages.nist.gov/800-63-4/sp800-63b/authenticators/
- OWASP Forgot Password Cheat Sheet: https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html
- Damm algorithm: https://en.wikipedia.org/wiki/Damm_algorithm ; Luhn: https://en.wikipedia.org/wiki/Luhn_algorithm ; Crockford Base32: https://www.crockford.com/base32.html
- BitLocker numerical password: https://msdn.microsoft.com/en-us/library/windows/desktop/aa376467(d=printer,v=vs.85).aspx ; key ID: https://support.microsoft.com/help/4530477
- Microsoft recovery code: https://support.microsoft.com/en-us/accounts-billing/manage/how-to-get-a-microsoft-account-recovery-code ; GitHub: https://docs.github.com/en/authentication/securing-your-account-with-two-factor-authentication-2fa/configuring-two-factor-authentication-recovery-methods ; Apple: https://support.apple.com/en-us/109345
- 1Password Emergency Kit: https://support.1password.com/emergency-kit/ ; Bitwarden: https://bitwarden.com/help/two-step-recovery-code/ , https://bitwarden.com/help/emergency-access/
- Signal: https://signal.org/blog/signal-pins/ ; https://support.signal.org/hc/en-us/articles/360007059792 ; https://9to5mac.com/2020/05/21/signal-registration-lock/
- Bailey et al., SOUPS 2021: https://www.usenix.org/system/files/soups2021-bailey.pdf
- Sophos SafeGuard: https://docs.sophos.com/esg/sgn/8-3/admin/en-us/esg/SafeGuard-Enterprise/concepts/Welcome_WebHelpDesk.html ; Check Point Remote Help: https://sc1.checkpoint.com/documents/R81.20/SmartEndpoint_OLH/EN/Content/Topics-EPSG-R81.20/Remote-Help-to-FDE-Users.html
- Lightspeed: https://k-series-support.lightspeedhq.com/hc/articles/1260804647049 ; Tekmetric: https://support.tekmetric.com/hc/en-us/articles/24816687310743-Tekmetric-Ownership-Update ; Ascend: https://help.ascendsoftware.com/hc/en-us/articles/25528816451091-Forgot-Username-or-Password ; Loyverse: https://help.loyverse.com/help/pin-code-access
- Windows local reset: https://support.microsoft.com/windows/security/change-or-reset-your-local-account-password-in-windows ; UAC: https://learn.microsoft.com/windows/security/application-security/application-control/user-account-control/how-it-works
- FBI IC3 SIM swap: https://www.ic3.gov/PSA/2022/PSA220208 ; IC3 2023 report: https://ic3.gov/annualreport/reports/2023_ic3report.pdf
- SMS.ru prices: https://sms.ru/price ; Yandex Postbox: https://yandex.cloud/en/docs/postbox/pricing ; Postmark: https://postmarkapp.com/pricing
- 152-FZ localisation: https://www.unisender.com/ru/blog/otvetstvennost-za-personalnye-dannye-trebovaniya-k-lokalizacii/ ; Kazakhstan: https://www.gse.kz/en/blog/personal-data-storage-kazakhstan
- Kazakh layout: https://en.wikipedia.org/wiki/JCUKEN
