# TW-41 owner recovery: proponent position

Role: proponent of the owner's idea. In short: a paper recovery code per owner, a rare and skippable "do you still have it?" check, and regeneration after the owner re-enters their PIN. All of this can ship offline in #41. Email and SMS are a later, server-backed last line. They stay out of #41.

## 1. Why the idea fits this product

- **It works offline.** The workshop PC cannot rely on the internet (brief), and no cloud server exists. A paper code needs neither. Google, GitHub, Microsoft and Apple all keep a printable code as the fallback that needs no network or phone [1][2][3][4].
- **It matches the threat model.** ADR 0010 says the PIN only stops colleagues from acting under each other's names. Anyone with the file can already edit the tables. So the code has one job: let the real owner back in through the app, while a colleague at the PC cannot guess it. It does not need to resist file theft, because nothing in this app does.
- **It covers the case that matters.** The case is a single owner who forgot the PIN. "Create two owners" (the current first-run advice) helps only workshops that have two trusted people. Many small workshops have one.
- **It meets the standard.** NIST SP 800-63B-4 §4.2.1.1 asks for at least 64 random bits, a hashed verifier, invalidation after use and a new code after use. §4.2.3 asks for a notification after recovery [5]. The design below meets all of these.

## 2. Code format

**Recommendation: 4 groups of 5 characters in the Crockford Base32 alphabet. Each group is 4 random characters plus 1 check character.**

```
K7Q2M-9XHD4-T0RVB-W3NE8
```

| Property | Value |
|---|---|
| Alphabet | `0123456789ABCDEFGHJKMNPQRSTVWXYZ` (Crockford: no I, L, O, U) [6] |
| Random part | 16 characters × 5 bits = **80 bits** from `SecureRandom` (NIST floor is 64 [5]) |
| Check | Per group, 1 Luhn mod 32 character over the group's 4 characters and the group's position |
| Length typed | 20 characters. Hyphens and spaces are optional on input |
| Lenient decoding | `O`→`0`, `I`/`L`→`1`, lower case accepted (Crockford rules [6]) |
| Stored | BCrypt hash with the existing `{bcrypt}` encoder, never the plain code |

**Why characters and not words.** BIP39 phrases and EFF wordlists are excellent for English speakers. EFF's short list has unique 3-letter prefixes and words at least edit distance 3 apart [7]. BIP39 packs 128 bits plus a 4-bit checksum into 12 words [8]. But half of the target market is Russian-speaking. English words would be misspelled and transliterated by ear. A Russian wordlist would make the code depend on the locale, and typing it would need a Cyrillic layout. Grouped characters look the same in every language. The big vendors chose them for the same reason: Microsoft uses 25 characters [3], Apple 28 characters in groups [4], GitHub `xxxxx-yyyyy` [2], 1Password a 34-character dashed Secret Key [9].

**Why a check character in every group.** Crockford's own mod-37 check symbol uses `* ~ $ = U` [6]. Those are awkward to handwrite and type. A Luhn mod 32 check per group stays inside the alphabet. It catches every single wrong character in a group and almost every swap of two neighbours. Most important for the UX, the app can say **"group 3 does not look right"** before it ever compares hashes. A typo then never counts as a failed guess.

**Russian keyboard layout.** A Russian user with the RU layout active who types the printed `K` presses the key labelled K and gets `Л`. The input field maps Cyrillic characters to Latin by physical key position (ЙЦУКЕН→QWERTY, so `Л`→`K` and `Ф`→`A`). The per-group check then confirms the result. If a character cannot be mapped, the field shows "Switch the keyboard to English". This needs a unit test per layout, plus a check of how JavaFX reports key codes under the RU layout (assumption: we map characters, not key codes).

**Handwriting.** The usual pairs that get confused are already handled: no `O`/`I`/`L`/`U` in the alphabet, and lenient decoding for `0`/`1`. The pairs `5/S`, `2/Z`, `8/B` and `6/G` remain. The per-group check catches a single misread. The printed sheet uses a monospace font with a slashed zero, so a handwritten copy starts from clear glyphs.

**Considered alternative: digits only.** 80 bits needs 25 digits. With a Damm check digit per group that is 5×6 = 30 digits. It has no layout problem and works on a numpad, but it is 50% longer to type. I keep Crockford as the default and list digits as an option for the owner to decide.

## 3. The printed sheet

One A4 page in the UI language, printed through JavaFX `PrinterJob`. There is also "Save as PDF", with a warning not to keep the file on this PC.

- Header: "Twister: owner recovery sheet". It shows the workshop name, the owner's name, the issue date and the **sheet number** (a counter that grows with each regeneration, "Sheet 2").
- The code in 20–24 pt monospace, one group per box.
- Three steps: "Forgot your PIN? On the sign-in screen pick your name → *Forgot PIN* → type this code → choose a new PIN."
- Storage advice: "Keep it at home or in a safe, **not at the workshop computer**. Anyone who has this sheet can take over owner access."
- An empty 4×5 grid with the allowed alphabet printed under it, for a handwritten second copy.

Many workshops will have no printer on the first day. So the screen itself works as the sheet: the code in large type, then "I have written it down".

## 4. Flows

**First run** (extends `FirstRunViewModel`): name → PIN → **code screen** (print / save / "I wrote it down") → **confirm by typing the full code** → signed in. The confirmation is required. It proves the copy is correct, the same idea as a crypto wallet's backup check. "Show the code again" is allowed until it is confirmed.

**Existing installations**: an owner whose account has no code gets the same wizard right after the next sign-in. "Later" works at most 3 times within 7 days. After that, a banner stays on every owner screen until the code is confirmed.

**Recovery** (sign-in screen, owner tiles only): "Forgot PIN?" → type the code → set a new PIN twice → the old code is spent, and a **new code is shown and must be confirmed** (NIST §4.2.1.1 [5]). Throttling: 5 wrong codes per account → a 15-minute lock that doubles each time, with the counter **persisted** in SQLite (unlike the PIN counter, so a restart does not reset it). A well-formed code that matches a retired sheet's hash (kept for this purpose only) gets the answer "This is sheet 1, replaced on 2026-12-10". Notification (NIST §4.2.3 [5]): an audit entry, plus a one-time banner for **every** owner on their next sign-in: "Owner access of *Name* was recovered with the recovery code on *date, time*".

**Settings → Recovery code** (owner only): status (sheet No., confirmed on, last checked), **Check my code**, **Make a new code**, and the reminder toggle.

## 5. Regeneration rules

- Only the owner of the code can regenerate it, while signed in **and after re-entering the PIN**. This is the owner's idea, and it is the same re-check Bitwarden asks for before showing its recovery code [10].
- A new code invalidates the old one at once, as at Google, GitHub and Microsoft [1][2][3]. The sheet number grows. Other owners get the banner.
- Another owner cannot see or make your code. They can already reset your PIN (ADR 0010), which is enough.
- Deactivating an owner deletes their code verifier. A former employee's sheet becomes waste paper.
- One code per owner, never one per workshop. Using a code resets only that owner's PIN and changes no roles.

## 6. The periodic check

Signal asks for its PIN on a spaced-repetition schedule (12 h, 1 d, 3 d, 7 d, 14 d, then less often). It has a toggle to turn the reminders off [11][12]. WhatsApp asks about once a week [13]. In a SOUPS 2021 study, 89% of Signal users said they rarely or never had trouble recalling the PIN. About a quarter turned the reminders off, mostly because they kept the PIN in a password manager [14]. One difference matters: their PIN lives in memory, our code lives on paper. So the check here is about **possession**, not memory, and it must be much rarer.

- **Schedule:** 30 days after confirmation, then 90 days, then every 180 days (about twice per season).
- **Trigger:** only right after an owner signs in with their PIN, before the board opens. Never in the middle of a task and never on another person's session. If an owner's session stays open for days, the check runs at the first owner activity of the next day.
- **Actions:**
  - **Check now** (type the full code).
  - **Not now: the sheet is at home** (snooze 3 days, up to 3 times, then a banner).
  - **I lost it: make a new one** (PIN re-entry → new sheet).
- **On a wrong code:** the per-group check points to the typo first. A well-formed but wrong code offers "Is this an older sheet?" and then regeneration. A failed check never locks anything, because the owner is already signed in.
- **Opt-out:** a toggle in Settings, on by default, as in Signal [12].

## 7. Weaknesses and mitigations

| Weakness | Mitigation |
|---|---|
| The check pushes people to keep the sheet next to the PC | It runs twice a year, "the sheet is at home" is a first-class answer, and the sheet itself says not to keep it at the PC |
| It teaches people to type secrets into prompts | The prompt appears only inside Twister, only after a PIN sign-in, and always on the same screen. The app is offline, with no links or e-mails that could imitate it |
| An employee finds the sheet | Every use triggers a banner for all owners and an audit entry. The owner can regenerate at any moment. The sheet carries no PIN |
| Code and PIN both lost, single owner | The code fails here. Honest answer for now: the two-owner advice stays, and a support procedure that edits the file needs Windows access, which the threat model already concedes. This is a follow-up |
| Shared Windows account | Out of scope by ADR 0010. Disk and account security stay Windows' job |

## 8. Email and SMS: the later last line

These need a **cloud account service**: a verified owner address, a provider, and the desktop online at the moment of recovery. The flow: "Send a code to i***@mail.ru" → the server sends an issued code valid ≤24 h by email or ≤10 min by SMS (NIST §4.2.1.2 [5]) → the desktop verifies it with the server → a **waiting period** (for example 72 h) with notices to every owner address → new PIN.

- SMS is a "restricted" authenticator in NIST (§3.1.3.3, §3.2.9), because of SIM swap and number porting. It must never be the only path [15].
- For Russian users, 152-FZ requires the primary personal data store to be in Russia, and cross-border transfer rules changed again in 2026 [16]. Belarus and Kazakhstan have their own laws, and the GDPR covers the English-speaking EU markets. Hosting and legal review must happen before any email is collected. These are assumptions to verify with a lawyer.
- SMS costs a few rubles per message in Russia (assumption, unverified). Email is close to free, but deliverability to mail.ru and yandex.ru needs SPF, DKIM and DMARC.

## 9. Phased plan

| Phase | Content |
|---|---|
| **#41 now (offline)** | Code format and generator. `owner_recovery_codes` table (user, hash, sheet No., issued/confirmed/last-checked/next-check, failures, locked-until, retired hashes). First-run and existing-install wizard. "Forgot PIN?" on sign-in. Settings page. Regeneration with PIN. Periodic check with toggle. Printed sheet. Banner and audit entry. **Amend ADR 0010** (replace "No recovery yet" and add the code to the threat model) |
| Follow-up | Last-resort support procedure for code + PIN lost. Digits-only format, if the owner prefers it |
| Cloud phase (new ADR) | Owner email, later SMS, as the last line with a waiting period and notices. Data residency per country |

## Sources

1. Google: Sign in with backup codes. https://support.google.com/accounts/answer/1187538
2. GitHub: Configuring 2FA recovery methods. https://docs.github.com/en/authentication/securing-your-account-with-two-factor-authentication-2fa/configuring-two-factor-authentication-recovery-methods
3. Microsoft: How to get a Microsoft account recovery code. https://support.microsoft.com/en-us/accounts-billing/manage/how-to-get-a-microsoft-account-recovery-code. On the 5×5 layout: https://askleo.com/microsoft-account-recovery-code-what-why-instructions/
4. Apple: Set up a recovery key for your Apple Account. https://support.apple.com/109345
5. NIST SP 800-63B-4, account recovery (§4.2.1.1, §4.2.1.2, §4.2.3). https://pages.nist.gov/800-63-4/sp800-63b/events/
6. Crockford: Base32. https://www.crockford.com/base32.html. IETF draft: https://datatracker.ietf.org/doc/html/draft-crockford-davis-base32-for-humans-01
7. EFF: New wordlists for random passphrases. https://www.eff.org/deeplinks/2016/07/new-wordlists-random-passphrases
8. BIP-39. https://bitcoin.org/bip/39/
9. 1Password: About your Secret Key. https://support.1password.com/secret-key-security/
10. Bitwarden: Recovery code for two-step login. https://bitwarden.com/help/two-step-recovery-code/
11. Signal: Introducing Signal PINs. https://signal.org/blog/signal-pins/
12. Reminder intervals: https://9to5mac.com/?p=647100. Toggle: https://nerdschalk.com/how-to-disable-pin-reminders-on-signal/
13. WhatsApp: About two-step verification. https://faq.whatsapp.com/general/26000021
14. Bailey et al., "I have no idea what they're trying to accomplish", SOUPS 2021. https://arxiv.org/abs/2106.09006
15. NIST SP 800-63B-4 §3.1.3.3, §3.2.9. https://pages.nist.gov/800-63-4/sp800-63b/authenticators/
16. 152-FZ cross-border changes 2026. https://www.sostav.ru/blogs/293571/113022
