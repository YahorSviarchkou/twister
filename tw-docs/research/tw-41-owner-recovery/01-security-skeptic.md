# Owner recovery: the security skeptic's position (TW-41, round 1)

## 1. What recovery actually defends against

ADR 0010 is honest about its threat model. The PIN keeps colleagues from acting under each other's names. Anyone who can read or write the SQLite file already has full control: they can crack a PIN of at most 10^6 values, or just `UPDATE user_account_roles`. That is the bar every proposal has to be measured against.

- **The attacker that matters** is a colleague at the shared PC who has the app and the keyboard but does not tinker with files: front desk, mechanic, an apprentice, a former employee who comes back for a visit.
- **The attacker that does not matter** is someone with file access. No recovery design can stop them, so no design should pay for trying.
- **The asset** is `USERS_MANAGE`. Whoever holds it can make themselves an owner, reset every PIN and deactivate people. A recovery code is a bearer token for that asset. Its holder becomes "the owner" without being the owner. That makes it the most powerful secret in the workshop, more powerful than any one PIN, because it outlives PIN changes.

So the question is not "how strong is the code". It is: **who can get hold of the code, and does the owner find out when it is used?**

## 2. Attacking the owner's idea

### 2.1 Paper code: the drawer problem

The easiest place for a workshop owner to keep a recovery sheet is the drawer under the PC. A sheet there turns every employee into a potential owner. Strength does not help: a 256-bit code read off paper is worth exactly as much as a 20-bit one. The paper code is still the right primary mechanism, because it works offline, costs nothing and needs no third party. NIST SP 800-63B-4 lists saved recovery codes first among recovery methods (§4.2.1.1). But it is only safe if **using it can never go unnoticed**. That is the requirement that matters, not entropy.

### 2.2 Silent takeover vs. visible takeover

Walk through the abuse case. An employee finds the sheet, opens "Forgot PIN", resets the owner's PIN, signs in as owner and gives themselves the `OWNER` role. The app then consumes the old code and, following the NIST "invalidate and reissue" rule (§4.2.1.1), shows the new code to the person at the keyboard: the attacker. The real owner now has a PIN that does not work and no valid sheet, and the attacker holds both.

The one saving grace is that resetting the PIN breaks the owner's next sign-in, so the owner does notice. The design has to keep that tripwire and strengthen it:

- Recovery **only resets the PIN of the existing owner the code belongs to**. It must not create accounts, change roles or pick an arbitrary user.
- Every recovery and every regeneration writes an access event (what, which owner, when). At their next sign-in, **every** owner sees a banner they must acknowledge: "Owner access for Anna was recovered with the recovery code on 10 Dec at 14:32." NIST requires a notification after any recovery (§4.2.3) and after a new authenticator is bound (§4.1.2.1). The in-app banner is the offline equivalent.
- An employee with file access can delete that event, but the threat model already gives up on them. Against colleagues, the banner is enough.

The final backstop, when an attacker has taken over and holds the new sheet, cannot be another secret. It has to be **control of the PC itself**, as Section 4 explains.

### 2.3 Brute force of the code hash from a copied database

This attack is real but nearly irrelevant. Anyone who has a copy of the database can crack the owner's PIN within minutes. If they can write to the live file, they do not need any secret at all. The only extra exposure the code adds is a read-only copy (a backup on a USB stick, a file sent to support): a cracked code stays valid after the owner changes their PIN. NIST's floor of **64 bits from an approved RNG, stored hashed** (§4.2.1.1) closes that gap cheaply. With 64 bits, offline cracking is out of reach even with a fast hash. Anything beyond that, such as Argon2 tuning, peppers or a hardware key, is over-engineering for a file whose PIN hashes sit right next to it.

Online guessing through the app is not a risk at 64 bits, even with the existing 5-per-minute lockout.

### 2.4 Email and SMS: the last line that is really the first hole

The "last line of defence" is the weakest link in the chain:

- **It cannot exist now.** A desktop app with no server cannot send or verify anything. Both channels need a vendor backend, a provider, and personal-data processing under RU 152-FZ, BY, KZ and GDPR (other papers cover the cost side).
- **SIM swap.** NIST restricts PSTN/SMS authenticators. It requires alternatives, wants risk signals such as SIM change and porting checked (§3.1.3.3), and limits SMS recovery codes to 10 minutes (§4.2.1.2). The FBI counted 1,611 SIM-swap complaints with $68M in losses in 2021, up from 320 complaints over 2018–2020. In Russia, criminals have obtained duplicate SIMs of corporate numbers with fake passports and powers of attorney (Izvestia).
- **The mailbox.** In a small workshop the "owner's email" is often the shared workshop mailbox that the front desk reads (an assumption, but a very likely one). Email recovery would then hand owner rights to exactly the colleague the PIN is meant to stop. Business email compromise caused $2.9B in reported losses in 2023 (FBI IC3).
- **An employee who changes the owner's contact.** Once someone gets owner rights once (via the drawer sheet), changing the recovery email or phone to their own makes the takeover permanent. NIST allows an address only after a confirmation code (§4.2.1.2) and wants notification through an independent channel (§4.1.2.1). Offline, the app can do neither.
- **Social engineering of support.** As soon as a vendor can "reset the owner", the attack becomes "call support and say you are the owner". The safest support is support that has nothing to hand out.

Verdict: email and SMS stay out of #41 and out of the MVP. In the cloud phase they should be at most a *notification* channel ("your owner access was recovered"), which is valuable and hard to abuse, and not a *recovery* channel.

### 2.5 Periodic code check: training the wrong habit

This is the part I object to most:

- **It pulls the paper to the PC.** To pass a check, the owner has to fetch the sheet and type the most powerful secret in the workshop into the shared PC, in front of the colleagues it is meant to protect against. After the third prompt, the sheet will live in the drawer under the keyboard "for next time". The check creates the drawer problem it is meant to prevent.
- **It rehearses typing secrets into prompts.** Users who answer recurring prompts for secrets become easier to phish. NIST abandoned periodic password changes for a related reason (§3.1.1.2: verifiers "SHALL NOT require subscribers to change passwords periodically").
- **Signal is the wrong analogy.** Signal's reminders rehearse a *memorized* PIN. Remembering is the goal, and typing it on your own phone exposes nothing new. Even so, 24% of Signal PIN users in a SOUPS 2021 study had turned reminders off, a quarter of them because of annoyance. A paper code is not memorized, so a check of it rehearses nothing useful.

**Replacement:** a check that needs no secret. Every printed sheet carries a non-secret *sheet ID*: the issue date and a short fingerprint, for example `2026-12-10 · K7QF`, derived from the code with a separate hash and too short to help an attacker. Every 90 days the app asks the owner one question: "Your current recovery sheet is K7QF, issued 10 Dec 2026. Do you know where it is? [Yes] [No, print a new one]". The owner can check the paper against it without typing anything secret.

### 2.6 Regeneration behind the PIN

The owner types their PIN at the front desk dozens of times a day, and shoulder-surfing is the main way colleagues learn it. Anyone who has watched the PIN is already "the owner" in the app. Putting regeneration behind it adds a new abuse case rather than a new protection: **silent invalidation**. A colleague regenerates the code, throws the new sheet away, and the real owner's paper is dead without them knowing. Regeneration must therefore write the same access event and show the same banner to every owner, including "the sheet K7QF is no longer valid".

## 3. Other cases

- **Former employee.** Recovery needs physical presence at the PC, so a photographed sheet is a low risk once the person has left. It is still cheap to prompt: when the owner deactivates someone, the app suggests "If they might have seen your recovery sheet, print a new one." A deactivated *owner*'s code has to die together with their account.
- **Shared Windows account.** On a shared account every employee has file access, so ADR 0010 already concedes the data. Recovery cannot fix that, and the first-run guidance should say so (a separate Windows administrator account, device encryption where Windows offers it).
- **LAN server (ADR 0006).** Recovery must never be reachable over the LAN or the web UI. Only the console of the desktop PC may accept a recovery code. A recovery endpoint on Wi-Fi turns "physical presence" into "anyone in range".
- **A vendor master code.** One code shared across installations is a backdoor and leaks once for all customers. It is unacceptable.

## 4. The honest last line: whoever controls the PC

Because file access is already full control, the true last line of defence is control of the machine, not email. A documented break-glass step needs no server and no secret: run the app once with `--recover-owner` from an elevated (administrator) prompt, and it resets a chosen owner's PIN and leaves the same access event and banner. It adds no power that an administrator lacks today. It only replaces "edit SQLite by hand" with a safe, traceable step. Caveat: on a shared Windows account where everyone is an administrator, this lowers the skill bar for colleagues. Requiring UAC elevation and leaving a visible trace are the mitigations, and the threat model already accepts the rest.

## 5. Where the owner's design is over-engineered

Email and SMS without a server, typing the secret in periodically, anything beyond 64 bits and the existing BCrypt hashing, and several codes per owner. One live code per owner plus a second owner (the offline form of NIST's "recovery contacts", §4.2.1.3) covers the real failure modes.

## 6. Minimal safeguards I insist on

1. One recovery code per owner, at least 64 bits from `SecureRandom`, stored only as a hash and shown once. No "show my code again".
2. Single use: it is consumed on use and replaced by a new one, as NIST requires.
3. Recovery resets only the PIN of the owner the code belongs to. No new accounts, no role changes.
4. Every recovery and every regeneration writes an access event. Every owner sees a banner at next sign-in until they acknowledge it, and the banner names the invalidated sheet ID.
5. Recovery is accepted only on the desktop console, never over the LAN server or a future web UI.
6. The code is invalidated when its owner is deactivated. The app prompts to regenerate when staff leave.
7. The periodic check never asks for the code. It shows the sheet ID and asks "do you have it?"
8. An elevated-admin break-glass leaves the same trace.

## 7. Unacceptable

- Silent recovery or regeneration (no event, no banner).
- Recovery that creates accounts or grants roles.
- A code that can be viewed again or is stored reversibly.
- Any recovery reachable over the network.
- A vendor master code, or vendor support able to reset an owner.
- Email or SMS as a *recovery* channel without notification to the old address and a delay before the change takes effect. In the MVP: no email or SMS at all.
- Periodic prompts that make the owner type the code.

## Sources

- NIST SP 800-63B-4, *Digital Identity Guidelines: Authentication and Authenticator Management* (2025): §3.1.1.2, §3.1.2, §3.1.3.3, §4.1.2.1, §4.2.1.1–4.2.1.3, §4.2.3. https://pages.nist.gov/800-63-4/sp800-63b.html
- OWASP Forgot Password Cheat Sheet (tokens: single use, expiry; notify the user after a reset; rely on saved recovery codes). https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html
- FBI IC3 PSA, "Criminals Increasing SIM Swap Schemes to Steal Millions of Dollars from US Public" (2022). https://www.ic3.gov/PSA/2022/PSA220208
- FBI IC3, *Internet Crime Report 2023* (BEC: 21,489 complaints, about $2.9B). https://ic3.gov/annualreport/reports/2023_ic3report.pdf
- Izvestia, on duplicate SIMs of corporate numbers obtained with fake passports and powers of attorney. https://iz.ru/en/1978585/ivan-petrov-ekaterina-budanceva/start-creep-who-helps-scammers-get-anonymous-numbers
- Bailey et al., "I have no idea what they're trying to accomplish: Enthusiastic and Casual Signal Users' Understanding of Signal PINs", SOUPS 2021. https://www.usenix.org/system/files/soups2021-bailey.pdf (arXiv 2106.09006)
- Signal support, PIN reminders. https://support.signal.org/hc/en-us/articles/360007059792
- Dark Reading, "Almost half of former employees say their passwords still work". https://www.darkreading.com/threat-intelligence/almost-half-of-former-employees-say-their-passwords-still-work
- Verizon DBIR 2024 and 2025 SMB snapshot (privilege misuse among SMB breaches). https://www.verizon.com/business/resources/reports/dbir/
- ADR 0010 (threat model), ADR 0006 (LAN server), in `tw-docs/adr/`.
