# Owner recovery: fact-check and precedents (industry researcher, round 2)

Role: fact-checker. **OK** = confirmed against the source, **FIX** = wrong or misleading, **UNVERIFIED** = I could not confirm it. [Sn] refers to my round-1 sources; [Nn] are new ones, listed at the end.

## 1. Claim check

**NIST SP 800-63B-4** [S27]
- **OK** §4.2.1.1 verbatim: the CSP "SHALL invalidate that recovery code and SHALL issue a new saved recovery code". Same for the 64-bit floor and hashed storage.
- **OK** Notifications: §4.2.3 ("In all cases, account recovery SHALL cause a notification"). §4.1.2.1 requires the notice to go "via a mechanism independent of the transaction".
- **OK** SMS is restricted; issued codes are valid 10 min by SMS and 24 h by email.
- **FIX** (pragmatist): 16 digits with one check digit leaves 15 random digits, about 50 bits, **below the 64-bit floor**. The throttling argument may hold, but then the ADR must not claim NIST conformance.
- **FIX** (skeptic): a second owner is not "the offline form of recovery contacts". A NIST recovery contact only *receives an issued code* and passes it on. The right precedent is Windows' "another administrator can reset" [S16].
- **FIX, minor** (skeptic): NIST dropped periodic password changes because users make predictable changes. The link to phishing habits is the skeptic's inference.

**Signal, WhatsApp, the 235-user study**
- **OK** 12 h, 1 d, 3 d, 7 d, 14 d, from launch press [S30]; the blog only says reminders "get less frequent" [S29].
- **FIX** (pragmatist): the intervals are attributed to Signal support; the source is the 2020 press.
- **UNVERIFIED** Anything after 14 days.
- **OK** Bailey et al. [S32]: 24% disabled reminders (pragmatist's "about 23%"); of these 51% use a password manager and 24% found them annoying; 76% verify when prompted.
- **Key point:** all of this concerns a **memorized** PIN. No paper cites evidence for periodically retyping a **written** code.
- **UNVERIFIED** WhatsApp "about once a week": seen only in a search snippet.
- **New:** the WhatsApp FAQ says the 6-digit PIN is being replaced by a password [S34].

**SMS and personal-data law**
- **OK** SMS.ru [N1], monthly sender-name fees: MTS 3,000 ₽, MegaFon 2,550 ₽, Beeline 2,080 ₽, and **Tele2 2,450 ₽** for template (transactional) messages. Price per SMS: 8.36–8.50 ₽.
- **FIX** (pragmatist): the four operators cost **about 10,000 ₽ a month**, not 7,500.
- **UNVERIFIED** Beeline KZ 13,000 ₸ (the cited page returns 404); the Belarus registration time.
- **OK in substance** 152-FZ art. 18(5) requires initial collection in Russia. Fines of 6M ₽ and 18M ₽ on repeat match Administrative Code 13.11 parts 8–9 as I know them (not re-fetched).
- **UNVERIFIED** "Cross-border rules changed again in 2026" (proponent; a marketing blog). KZ and BY details need a lawyer.

**SIM swap and business email compromise (BEC)**
- **OK** Skeptic's IC3 figures: 320 complaints and $12M (2018–20); 1,611 complaints and $68M (2021) [S40]. BEC 2023: 21,489 complaints, $2.9B [N3].
- **Caveat** My own 2022 and 2023 figures are secondary. All of this is US data; there are no CIS figures.

**Code formats**
- **OK** Microsoft and GitHub invalidate old codes on regeneration [S25, S26]; GitHub issues 16 codes; Apple uses 28 characters kept off iCloud [S23]; Crockford's check symbols are `* ~ $ = U` [S42].
- **UNVERIFIED** GitHub's `xxxxx-yyyyy`, Apple's grouping, Microsoft's 5×5 layout (only Ask Leo; Microsoft says "25-digit" although the code has letters).
- **OK** BitLocker keys were the "second most common" helpdesk call at Microsoft, up to an hour each [N2]. It is an enterprise figure from about 2016.

## 2. Precedents on the disputes

**Code format**
- **Digits:** BitLocker is the mass-market precedent: digits only, with a per-group check [S20]. Digits sit on the same keys in ЙЦУКЕН and QWERTY.
- **Alphanumeric:** Microsoft, Apple, 1Password and GitHub ship letters to Russian users too, but **no vendor documents mapping Cyrillic to Latin by key position**. The proponent's mapping is plausible and unproven.
- **Length:** no long-lived precedent goes below 64 bits; BitLocker, Microsoft and Apple are at least 128.
- **Per-group check:** every position supports it.

**Periodic check**
- **Retyping (proponent, pragmatist):** the only precedents are messengers rehearsing a memorized PIN. No vendor asks users to retype a paper key; Apple, BitLocker and 1Password say "store it away".
- **Sheet ID and "where is it?" (skeptic, my round 1):** the precedent is the BitLocker **key ID**, a non-secret identifier printed with the key and shown at recovery to match the right paper [S22]. NIST's annual review of recovery contacts also asks for no secret.
- **Typing once at creation:** all positions agree.

**Last line before the cloud**
- **Support runbook (pragmatist):** this is the industry norm. Lightspeed does remote sessions [S2], only Tekmetric support assigns Owner [S6], Ascend routes admin email changes through support [S7]. This contradicts the skeptic's "no vendor reset"; no surveyed vendor refuses.
- **Signed challenge–response:** Sophos and Check Point do this for locked PCs, with "one-time login vs password change" [S35–S38]. The signature does not check *who* calls, so the identity procedure must still be written down.
- **Elevated `--recover-owner` (skeptic):** the precedents are a Windows admin resetting a local account [S16] and 1C file editing [S9, S10]. No vendor I found ships such a command: honest under ADR 0010, but new.

**Email in the cloud phase**
- **Recover:** Square, Lightspeed, Loyverse and Ascend recover by email [S1–S4, S7]. **Notify-only has no POS precedent.**
- **Safeguards with precedent:** Bitwarden's waiting period (at least 1 day) [S15]; Apple's recovery key, which **disables** standard recovery as an opt-out [S23]; NIST's mandatory notice.
- **The evidence favours** recovery with a delay, a notice to every owner and an Apple-style opt-out.

## New sources

- [N1] SMS.ru prices, fetched 2026-12-10: https://sms.ru/price
- [N2] Microsoft IT Showcase, self-service BitLocker recovery (the page is now 404; content confirmed via search): https://microsoft.com/en-us/itshowcase/self-service-bitlocker-recovery-key-tools-enhance-security-and-reduce-costs
- [N3] FBI IC3 Internet Crime Report 2023: https://ic3.gov/annualreport/reports/2023_ic3report.pdf
