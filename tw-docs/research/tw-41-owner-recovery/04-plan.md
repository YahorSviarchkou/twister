# Owner access: simplified plan after the debate (TW-41)

This is the implementation plan as agreed on 2026-12-12. See [ADR 0010](../../adr/0010-users-roles-and-pin-sign-in.md) for the implemented behavior and the [database diagram](../../diagrams/db-schema.mmd) for the final schema, including the sequence-based read position in `access_notice_reads`.

The debate (`01-*`, `02-*`, `03-synthesis.md`) produced a design that the owner found too heavy for the product's threat model (ADR 0010: the PIN only keeps colleagues apart; file access already means full control). This plan is the owner's simplification, agreed in discussion on 2026-12-12 and reviewed by a Claude agent and Codex `caliper` (gpt-6.2-sol, high); their findings are folded in below.

## Owner decisions

- A workshop can switch PIN sign-in off. Then people sign in by picking their name, with no PIN; actions stay attributed to the person who picked their name.
- In name-pick mode anyone at the PC can pick any tile, an owner's included, and get that person's permissions. This is the owner's conscious choice: switching PIN off with more than one active person shows a warning that must be confirmed, and the Users screen shows a "PIN sign-in is off" notice while the mode is on. No further guard.
- An owner always has a PIN, in both modes (creation, promotion to owner and reactivation of an owner require one). In name-pick mode the owner still just picks their tile; the PIN is needed to switch PIN mode back on and for recovery.
- In name-pick mode a PIN is optional for other people. When PIN mode is switched on, people without a PIN set one at their first sign-in; the switch dialog lists them and warns that whoever signs in first sets the PIN.
- Switching PIN off first gives the acting owner a recovery code if they have none. Switching PIN on requires the acting owner's PIN (or recovery) and ends the current session.
- The recovery code is 8 letters and digits. No support script, no vendor-signed codes, no email in this work (email comes with the cloud phase; SMS never). No periodic reminder, no persisted lockout, no check digits, no printed sheet: the code is shown on screen once.
- In name-pick mode there is no idle lock; the shell's existing "Switch user" action (Ctrl+L) becomes "Sign out" in both modes.

## Order: B first, then A

Every installation is in PIN mode today, so B closes #41 on its own; A then reuses B's code issue step and its access log. Each gets its own issue, branch and PR.

## B. Recovery code (#41)

1. **Format.** 8 characters from the 30-character alphabet `23456789ABCDEFGHJKMNPQRSTVWXYZ` (no 0/1, I, L, O, U), shown as `XXXX-XXXX`, about 39 bits, from `SecureRandom`. Input ignores case, spaces and hyphens, maps letters typed in the standard Russian and Ukrainian layouts to the Latin letters on the same physical keys, shows the normalised text as the user types, then requires exactly eight alphabet symbols. A dedicated input field (the PIN field accepts digits only). Kazakh layout is deferred.
2. **Storage.** A BCrypt hash (the existing `{bcrypt}` encoder) of the canonical eight characters in a new nullable column of `user_accounts`, owners only, plus a "saved" flag set when the owner confirms they wrote it down. The plain code never reaches storage, logs or DTOs and is returned only after the transaction commits.
3. **Issued** at first run right after the first owner's PIN; to existing owners without a code (or with an unconfirmed one) at their next sign-in, postponable; from Settings ("New recovery code") after re-entering the PIN, which replaces the old one at once; after a recovery.
4. **Shown once** on a screen with a "Copy" button and the note "Write it down and keep it away from this PC; do not save it here". The clipboard is cleared after about a minute if it still holds the code. The owner confirms "I have written it down".
5. **Recovery.** "Forgot PIN?" on an owner tile → code → new PIN. One version-checked transaction sets the PIN, replaces the code hash and writes the access event; the new code is then shown as in 4. A used or replaced code is just a wrong code (same message). Wrong codes and wrong PINs share the in-memory limit of `SignInAttempts` (five in a row lock that person for a minute; the check and the counter update are serialised per account). The code resets only its owner's PIN and changes no roles or accounts. Recovery is desktop only, never through a future LAN or web client.
6. **Revocation.** The code is deleted when the owner is deactivated, loses the owner role, or has their PIN reset by another owner (that owner then issues a new one at their next sign-in). An ordinary own-PIN change keeps it.
7. **Access log and notices.** A new table `access_events` (id, kind, account, actor, at) records code recoveries, code issues and admin resets of an owner's PIN. Every other active owner sees each new event once at their next sign-in, tracked by one column `user_accounts.events_seen_until` (set to "now" when someone becomes an owner). Wording: "X restored access with the recovery code on 12.12 at 14:30. If it was not them, reset their PIN: that also cancels their code." A single owner's tile shows "PIN changed with the recovery code on 12.12" for seven days.
8. **Docs.** ADR 0010 amendment (recovery code, ~39 bits and why that is enough under its threat model, rate limit and the one-minute lock a colleague can cause, console only, email in the cloud ADR, SMS never). Remove `TODO(tw-41)` in `FirstRunViewModel`.

## A. Sign-in mode: PIN or name pick (new issue)

1. **Setting.** A new single-row table `access_settings` (`id = 1`, `sign_in_mode` `PIN` | `NAME_PICK`, `version`). No row means `PIN`. Separate from `workshop_settings`, whose row needs a workshop name.
2. **Accounts without a PIN.** `user_accounts.pin_hash` is `NOT NULL` in a STRICT table referenced by the order history, so it is not rebuilt: a new column `pin_set` (default 1) marks accounts without a PIN, which store the hash of a random value. The domain account gains "has a PIN".
3. **Use cases.** `ChangeSignInMode` (owner; PIN or recovery for switching on; logs the change in `access_events` with from/to; issues a code when switching off if missing); `SignInByName(userId)` refused in PIN mode; `SetOwnPin` for a person without a PIN in PIN mode (first sign-in); `CreateUser`/`UpdateUser`/`ReactivateUser` require a PIN for owners in both modes and for everyone in PIN mode; `SignInChoices` reports the mode and whether each tile has a PIN.
4. **Desktop.** Settings section "Sign-in" with the warning dialog; sign-in screen by mode, with the "set your PIN" step; "Sign out" replaces "Switch user"; `IdleLock` only in PIN mode; a mode change ends the session through the same cleanup as sign-out; the user dialog's PIN field optional where allowed.
5. **Docs.** ADR 0010 amendment: two sign-in modes, what name pick does and does not protect, the owner's responsibility and the warning.

## Effort (rough)

B: about 3–4 days. A: about 3–4 days.

## Noted, not in scope

`SignInChoices` failures reach the shell as an empty list and route to first-run setup, which then refuses (`ShellViewModel`); it should return an explicit first-run status. Proposed issue: "Tell the shell apart first run from a failed sign-in lookup".
