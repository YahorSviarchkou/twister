# Owner access recovery: debate brief (TW-41)

Working folder for the research debate on GitHub issue #41 "Recover owner access with a recovery code". Every participant writes only its own files here, in English.

## Product context

- Twister is a management app for repair workshops of personal light vehicles (bikes, kick scooters, e-scooters), aimed at CIS and English-speaking markets. The first goal is one real workshop running a season on it.
- MVP: a Windows desktop app (Java, Spring Boot, JavaFX) on one shared workshop PC, data in a local SQLite file (ADR 0009). The front desk and mechanics take turns at the PC.
- No cloud server yet: ADR 0006 (proposed) plans an embedded LAN server for tablets; a cloud server and customer-facing internet features are postponed to the product phase. Internet at the workshop cannot be assumed to be always available.
- Staff sign in with a 4–6 digit PIN, stored as a BCrypt hash; fixed roles OWNER, FRONT_DESK, MECHANIC; only an owner can manage staff and reset their PINs; five wrong PINs lock that person for one minute; the app locks after 10 minutes idle (ADR 0010, `tw-docs/adr/0010-users-roles-and-pin-sign-in.md`).
- Threat model (ADR 0010): the PIN keeps colleagues from acting under each other's names; it does not protect against someone with access to the files. Anyone who copies the SQLite file can brute-force a PIN hash or edit the tables. Data at rest is the job of the Windows account and disk encryption.
- Problem: if the only owner forgets their PIN, nobody can manage staff any more. Today the first-run screen only advises creating two owners (`TODO(tw-41)` in `tw-app-desktop/src/main/java/com/twister/desktop/access/FirstRunViewModel.java`).

## The owner's idea (starting point, to be challenged and improved)

1. A recovery code written on paper. The format is still open (length, alphabet, words vs characters, grouping, checksum, printed sheet vs handwritten).
2. Email as an additional channel, maybe SMS to a phone too. Email/SMS is the very last line of defence.
3. When an owner has been using the app for a long time without signing out, the app occasionally asks them to check the recovery code (type it in), so they remember where it is; if it is lost, they can regenerate it after re-entering their PIN ("password").

## Questions the debate must answer

- Which recovery mechanisms, in which layers, fit this product now (offline desktop MVP) and later (LAN server, cloud)?
- Recovery code format: what is easiest to write down and type correctly for workshop owners (Russian- and English-speaking), and strong enough for the threat model?
- Email/SMS: what do they need (server, providers, costs, deliverability in CIS countries, personal-data law such as RU 152-FZ, BY and KZ equivalents, GDPR for English-speaking markets), what attacks do they open (SIM swap, compromised mailbox, social engineering), and when can they realistically exist?
- Periodic code check: does it help, how often, what are the risks (training people to type secrets into prompts, annoyance, a code kept next to the PC), how do other products do it (for example messenger PIN reminders)?
- Regeneration: who can regenerate, what invalidates the old code, what happens on existing installations whose first run already passed.
- Abuse inside the workshop: an employee finding the paper, a former employee, a shared Windows account.
- What should be decided now for #41, what becomes follow-up issues, what needs an ADR (amendment to ADR 0010).

## Rules

- Research with real sources: web search and documentation (NIST SP 800-63B, vendor docs, security write-ups, regulations). Cite links. Say clearly when something is an assumption.
- Stay concrete: formats, numbers (entropy, lengths, intervals, costs), UX steps.
- Round 1: write `01-<role>.md` (your position paper). Round 2: read the other round-1 papers and write `02-<role>-rebuttal.md`. The moderator writes `03-synthesis.md`.
- Do not edit code, other participants' files or anything outside this folder. Do not commit.
