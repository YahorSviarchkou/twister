# Owner recovery: security skeptic's rebuttal (TW-41, round 2)

## 1. What I concede, and how my position changes

**My `--recover-owner` flag is weaker than I claimed.** The pragmatist describes the realistic workshop as one PC and often a single shared Windows account. On such a PC, Windows elevation stops nobody, and a documented command turns "edit SQLite by hand" into a one-line owner takeover for any colleague who reads the manual. Under ADR 0010 the attacker that matters is the colleague, so the gate that counts is the one a colleague cannot pass. A vendor that calls back the owner on the number recorded at contract time is that kind of gate. Windows elevation on a shared admin account is not. **I withdraw the public flag** and accept the vendor path, with the conditions in §2.3.

**The support runbook for workshop 1 is fine.** The owner is known personally, and the runbook only does deliberately what file access already allows. It must leave the same access event and banner as a code recovery.

**Entropy matters less than any of us wrote.** Online guessing through the app is hopeless even at 40 bits once attempts are throttled. Offline, 50 bits against BCrypt at Spring's default strength 10 is out of reach for a backup thief. My estimate is thousands of hashes per second per GPU (an assumption based on public hashcat bcrypt benchmarks), which means thousands of GPU-years. So the pragmatist is right that 16 digits are *secure enough* under ADR 0010. Below I argue for 64 bits for a different reason.

**Optional typing in the check is acceptable**, as the industry researcher proposes, as long as the owner chooses it: it is never the default button and never required.

**Email recovery in the cloud phase can be made acceptable** under strict conditions (§2.4). I move from "notify only" to "recover only behind a public delay".

## 2. What I still oppose

### 2.1 Code format

- **Against 80-bit Crockford (proponent).** The extra 16 bits buy nothing under ADR 0010. The cost lands where the danger is: a Russian or Kazakh layout. The proponent's fix, mapping ЙЦУКЕН characters back to QWERTY, is fragile. Kazakh, Ukrainian and Belarusian layouts differ from Russian, and the Windows Kazakh layout even puts Kazakh letters on the **number row** (Wikipedia, JCUKEN). Every "code doesn't work" at 9 a.m. with a customer waiting pushes the owner towards a workaround such as a photo on the PC or a sheet in the drawer. That is a security cost, not just a UX cost.
- **Against 16 digits / 50 bits (pragmatist)** only as a matter of defensibility, not real risk. NIST SP 800-63B-4 §4.2.1.1 says "SHALL include at least 64 bits". For four extra digits, the ADR can say "meets NIST" instead of "below NIST, justified by the threat model". That argument would also need to survive the LAN server (ADR 0006).
- **My pick: industry candidate A.** 20 random digits (≈66 bits) in five groups, each with a check digit (25 digits typed), BitLocker-style. Both main-row and numpad input are accepted, and number-row characters of the KZ/RU layouts are mapped to digits. That is a 10-entry table, not 32 letters per layout.

### 2.2 The periodic check

The proponent's flow has three buttons: "Check now / sheet at home / I lost it". The buttons are fine. Two details are not:

- **Escalation.** "Snooze 3 days, up to 3 times, then a banner" punishes the owner for keeping the sheet at home, and the easy way to stop the nagging is to bring the sheet to the PC. "Sheet at home" must be a final answer that reschedules the check. It must not be a snooze.
- **"Check now" as the lead action.** The prompt opens with the non-secret sheet ID, for example "Sheet 2 · K7QF, issued 10 Dec 2026. Do you know where it is?", with **Yes / I lost it / Check now**, in that order. Typing stays one tap away for those who want it.

Interval: 30 days, then every 180 days, as the proponent and the researcher propose. The pragmatist's 7 days is too early: the sheet has only just been put away.

### 2.3 The last line before the cloud: signed challenge–response

This is acceptable only if:

1. The response binds the installation ID, a fresh nonce, the **owner account ID** and an expiry of 24 h or less, and authorises exactly one action: reset that owner's PIN.
2. The vendor checks identity **by calling back the owner on the number recorded at onboarding**, never by trusting the caller. The front desk calling "for the boss" is the expected attack.
3. The private key is kept offline, and a per-key ID allows rotation. A leaked key unlocks every installation that does not separate Windows accounts, which are exactly the careful ones.
4. The use writes the same access event and banner as a code recovery.
5. An owner can turn "vendor unlock" off in Settings.

Without these conditions it is the vendor master key I called unacceptable, and that verdict stands.

### 2.4 Email in the cloud phase

The proponent's 72 h waiting period with notices to every owner address is the right shape, but in a single-owner shop the notice goes to the same shared mailbox the front desk reads. My conditions:

- During the wait, the **PC's sign-in screen shows** "Email recovery for Anna pending, completes Fri 14:00 [Cancel with owner PIN]". The real owner sees it at the PC, even without a PIN.
- Changing the recovery address needs the owner PIN, notifies the old address and waits 7 days.
- Setup warns against using a shared mailbox.
- SMS is never a recovery channel.

Without the visible delay on the PC, email should only notify.

### 2.5 Smaller points

- **Proponent's "15-minute lock that doubles each time", persisted.** A colleague can lock the owner out of recovery for days by typing wrong codes. OWASP warns against lockouts that attackers can trigger in forgot-password flows. Cap the lock at about one hour. At 64 bits that is still hopeless for a guesser.
- **"Show the code again until it is confirmed"** is acceptable only within the same first-run screen. Once the owner leaves that screen, the code is gone.
- **Keeping hashes of retired sheets** to answer "this is sheet 1, replaced on…" is acceptable. Store the sheet ID, not a second verifier.

## 3. Open disputes for the moderator

1. Length: 50 bits (pragmatist), 64–66 bits (researcher and me) or 80 bits (proponent). Alphabet: digits (pragmatist, researcher, me) or Crockford Base32 (proponent).
2. Check prompt: does it lead with typing (proponent, pragmatist) or with the sheet ID (researcher, me)? Is "sheet at home" final or a snooze?
3. Last line: support runbook now (all agree). Challenge–response before workshop 2 (pragmatist), and under which conditions. No public CLI flag (I now agree).
4. Email in the cloud: recover behind a delay that is visible on the PC, or notify only.
5. Recovery lockout: whether it is capped, and whether it is persisted.

## Sources

- NIST SP 800-63B-4 §4.2.1.1, §4.2.3: https://pages.nist.gov/800-63-4/sp800-63b.html
- OWASP Forgot Password Cheat Sheet (no lockout in forgot-password flows): https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html
- JCUKEN / Kazakh Windows layout, letters on the number keys: https://en.wikipedia.org/wiki/JCUKEN ; layout definitions: https://kbdlayout.info/how/Ә
- Microsoft, Windows keyboard layouts: https://docs.microsoft.com/en-us/globalization/windows-keyboard-layouts
- Round-1 papers: `01-proponent.md`, `01-pragmatist.md`, `01-industry-researcher.md`, `01-security-skeptic.md`
