# Owner recovery: what comparable products do (industry researcher, round 1)

Role: industry researcher. Question: how do comparable products handle "the only admin forgot the PIN or password", especially offline and on-premise ones, and which patterns fit Twister now (offline single PC) and later (LAN server, cloud)?

Markers: **[F]** is a fact with a source in the list at the end. **[I]** is my inference or assumption. Where I found no public documentation, I say so.

## 1. Findings by product family

### 1.1 Cloud POS and shop software: the PIN is a switch, the cloud account is the real authority

- **Square** [F]: owner and staff passcodes are viewed or regenerated in the web Dashboard; a locked-out owner uses the email password reset, then phone support [S1].
- **Lightspeed K-Series** [F]: 4-digit POS PINs are reset in the web Back Office; the Back Office password by a link to the admin email; support can connect remotely [S2].
- **Loyverse** [F]: every user, owner included, has a unique 4-digit PIN; only the owner or Employee Management users change PINs in the Back Office, whose password is recovered by email [S3, S4]. No separate "forgot owner PIN" flow exists, because email always reaches the Back Office.
- **Poster** [F]: a 4-digit PIN on top of the register login; the register also opens with the owner's email and password [S5].
- **Tekmetric** (auto shops) [F]: only vendor support can promote an account to Owner [S6].
- **Ascend** (bike-shop POS, desktop) [F]: "Your password to the Ascend software is encrypted, so we cannot look it up"; the owner resets staff passwords; the cloud portal uses email reset, and admin email changes go through support [S7].
- **RemOnline, Shopmonkey**: no public owner-recovery pages found. [I] Cloud SaaS, so email reset is the likely path.

**Pattern** [I]: in every POS with a cloud back office, the 4-digit PIN is never what recovers the account. The owner's email account at the vendor is the root, and vendor support sits behind it. This is the model Twister can reach only once a cloud exists.

### 1.2 On-premise CIS systems (iiko, r_keeper, 1C)

- **iiko, r_keeper**: searches in Russian and English found no public self-service procedure for a forgotten administrator password. The one Habr Q&A on r_keeper manager-station login points to checking the user directory and sync [S8]. [I] In practice these systems are serviced by integrator partners with database access, so "call your integrator" is the recovery path. That is a paid service relationship Twister does not have.
- **1C** (file mode) [F]: there is no built-in recovery for a lost administrator password in a file database. Community articles describe getting in by manipulating the `1Cv8.1CD` file or by moving the database to client-server mode [S9, S10]. [I] This matches Twister's threat model exactly: anyone who can access the file can already bypass the PIN, and the industry tolerates it.

### 1.3 Local password managers

- **KeePass** [F]: master key = password, key file and/or Windows account; no recovery, only backups [S11]. That stance follows from the data being encrypted with the key; **Twister's data is not encrypted with the PIN**, so it does not transfer [I].
- **1Password Emergency Kit** [F]: a PDF with sign-in address, email, the 34-character Secret Key, a blank for the password and a QR code; print it, keep it "somewhere secure", and give a copy to a trusted person [S12, S13].
- **Bitwarden** [F]: the two-step recovery code can be re-viewed after entering the master password; "after using a recovery code, a new one is generated" [S14]. **Emergency access**: a trusted contact requests access, the owner has a wait time (minimum 1 day) to deny, then it is auto-approved, takeover included [S15].

### 1.4 Operating systems and device makers

- **Windows local accounts** [F]: security questions (since 1803), a USB password reset disk that must be made *before* forgetting, or another administrator on the PC; failing all, Dell's supported answer is reinstalling [S16, S17]. Security questions are weak: attackers abuse them for persistence, and the CIS benchmark disables them [S18, S19].
- **BitLocker recovery password** [F]: 48 digits in 8 groups of 6; each group must be divisible by 11 and at most 720885, i.e. 16 random bits per group (128 total) plus a typo check against swapped and mistyped digits [S20, S21]. A key ID tells several keys apart [S22].
- **Apple recovery key** [F]: an optional 28-character code that *replaces* standard recovery. Print or write it down, keep it in more than one place, and not in Passwords, Notes or iCloud; if lost, "you'll be locked out of your account permanently" [S23]. User threads: recovery contacts cannot substitute for a lost key, and it must be made while the account is accessible [S24].

### 1.5 Account recovery codes in online services and NIST

- **Microsoft account** [F]: a 25-character recovery code. Generating a new one makes previous codes stop working, and generating one requires being signed in [S25].
- **GitHub** [F]: 16 single-use recovery codes, which can be downloaded, printed or copied. Generating a new set invalidates the old one [S26].
- **NIST SP 800-63B-4, Sec. 4.2** [F]: saved recovery codes need at least 64 random bits, are stored hashed, are invalidated after use and replaced, and are throttled (at most 100 consecutive failures, Sec. 3.2.2). Issued codes need at least 6 digits and expire in 10 minutes (SMS/voice) or 24 hours (email). Recovery contacts get an annual review reminder (SHOULD). Every recovery "SHALL cause a notification to be sent to the subscriber" [S27, S28].

### 1.6 Messenger PINs and periodic checks

- **Signal** [F]: there is no PIN recovery, because Signal cannot read the keys; that is why the apps send reminders that "get less frequent over time" [S29]. The reported schedule after setup is 12 hours, 1 day, 3 days, 7 days, 14 days (spaced repetition) [S30]. Users can turn reminders off after entering the PIN [S31].
- **Signal usability study** (SOUPS 2021, n = 235) [F]: 76% verified when prompted, 24% disabled reminders (of these 51% used a password manager, 24% found them annoying); 89% rarely had trouble remembering; 44% could not explain what the PIN was for, and the authors propose calling it "Account Recovery Password" [S32].
- **WhatsApp** [F]: once two-step verification is on, the app regularly asks for the PIN, about once a week. A registered email allows a reset link. A 7-day wait applies to resets on recycled numbers [S33, S34].

[I] What matters here: messengers check a **memorized** secret that the user types often anyway. The owner's idea checks a **written** secret that is meant to be stored away from the PC. That transfer is not direct (see 2.4).

### 1.7 Vendor challenge–response unlock

- **Sophos SafeGuard** [F]: the locked endpoint shows a challenge code; the user reads it to the helpdesk, which returns a response authorizing one action (e.g. logon after a forgotten password), with a spelling aid in the UI. Standalone clients use a recovery file created at setup instead [S35, S36].
- **Check Point FDE Remote Help** [F]: response length configurable (default 30 characters); modes "one-time login" and "remote password change" [S37, S38].
- **Microsoft offline activation** [F]: Installation ID out, Confirmation ID back, formerly by phone IVR, now via a portal [S39].

[I] For Twister: the app shows a challenge (installation ID + nonce + purpose); support, after checking identity, returns a response signed with a vendor private key; the app verifies with an embedded public key, offline, by phone or messenger. Risks: the vendor key is a master key for all installations, support can be socially engineered, and the support process does not exist yet.

### 1.8 SMS and email as recovery channels

- **SIM swap** [F]: FBI IC3 counted 1,075 SIM-swap complaints and about $48.8M in losses in 2023, and 2,026 complaints and over $72M in 2022. After a swap the attacker receives all SMS one-time codes [S40, S41].
- [I] Every product above that offers email reset owns a cloud service that sends the mail. A desktop app sending mail would need SMTP credentials stored on the PC, which the threat model already treats as readable. Email/SMS is a cloud-phase feature.

## 2. Patterns for Twister

### 2.1 Layers observed across the industry [I]

| Layer | Industry examples | Twister now | Twister later |
|---|---|---|---|
| Peer admin resets | Windows "another administrator", Ascend owner resets staff | Second owner (exists as advice) | Same |
| Saved code on paper | BitLocker, Apple, Microsoft, GitHub, 1Password kit | Core of #41 | Kept as the offline path |
| Trusted contact + delay | Bitwarden emergency access, NIST recovery contacts | No (no channel) | Cloud |
| Email / SMS issued code | Square, Lightspeed, Loyverse, WhatsApp | No | Cloud; email before SMS |
| Vendor challenge–response | Sophos, Check Point, MS activation | Possible, needs a support process | Replaced by cloud account |
| Physical/file access | 1C file DB, Windows reinstall | Exists de facto (ADR 0010) | Server admin |

### 2.2 Recovery code format [F where cited, else I]

- **Strength**: NIST's 64-bit floor for saved codes is the only published anchor [S27]. With throttling of code attempts at the UI (like the existing 5-wrong-PINs lock), 64 bits is far more than online guessing needs. Offline attacks are out of scope, because file access beats the PIN anyway [I].
- **Digits vs letters**: BitLocker uses only digits. Crockford Base32 drops I, L, O and U and decodes lookalikes, giving 5 bits per character [S42]. [I] For a mixed Russian/English audience, digits avoid the keyboard-layout trap: a Russian layout types Cyrillic С, Е, Н, Р instead of Latin C, E, H, P. A letter alphabet would need normalising lookalike Cyrillic letters to Latin, which is doable but more fragile.
- **Candidate A (digits)**: 20 random digits (66 bits) in 5 groups of 4, each group with a check digit, BitLocker-style. That is 5 × 5 = 25 digits typed, e.g. `48213-90577-31046-77290-15583`.
- **Candidate B (Base32)**: 13 Crockford characters (65 bits) plus 1 check symbol, as `7KQ4-M9TX-2HDR-W`.
- [I] Prefer A for the MVP: a dial-pad-style field, a per-group check that catches a typo before the attempt counts, and no layout issues. Words (BIP-39 style) are bilingual-hostile; separate word lists per language complicate support.

### 2.3 Lifecycle (consensus of Microsoft, GitHub, Bitwarden, NIST) [F]

Stored only as a hash; regenerating needs the current secret and **invalidates the old code** (Microsoft, GitHub); use **consumes the code and issues a new one** (Bitwarden, NIST); every use notifies (NIST). [I] For Twister, "notify" means a persistent banner for all owners plus an audit entry; installations past first run get a one-time prompt at the next owner sign-in ("Create your recovery sheet").

### 2.4 Periodic check [I unless marked]

Spaced reminders work for memorized PINs [F: S30, S32]. For a paper code, mandatory typing teaches the owner to keep the sheet next to the PC, against Apple's "store it away" advice [S23]. Better: a dismissible reminder "Do you still know where your recovery sheet is?" with "Yes" and "Make a new sheet" (PIN required), optional typing, about 1 month after creation and then every 6 months (closer to NIST's annual contact review [S27] than Signal's 12 hours), and a way to switch it off (24% of Signal users did [S32]).

### 2.5 The owner's three ideas against the evidence [I]

1. **Paper code**: the dominant industry pattern; make it the core of #41, with a printable sheet like 1Password's Emergency Kit (workshop name, date, short installation ID, the code, instructions).
2. **Email/SMS**: in the market it exists only behind a vendor cloud; SMS carries documented SIM-swap losses and NIST gives it the shortest code lifetime. Defer to the cloud phase, email first; a vendor challenge–response could bridge earlier if a support process exists.
3. **Periodic check**: precedent exists only for memorized PINs; adapt it to a "where is your sheet" reminder with optional verification.

Also: keep **two owners** as the first line (Windows' "another administrator"), and document the **physical/file path** as an honest last resort, as 1C users live with.

## Sources

- [S1] Square Community, passcode reset threads: https://community.squareup.com/t5/Payments-Troubleshooting/How-do-change-your-passcode/m-p/117446 ; https://community.squareup.com/t5/Square-Point-of-Sale/I-can-t-remember-my-passcode-to-get-into-square-POS-I-haven-t/m-p/723084
- [S2] Lightspeed K-Series help: https://k-series-support.lightspeedhq.com/hc/articles/1260804647049
- [S3] Loyverse, PIN code access: https://help.loyverse.com/help/pin-code-access
- [S4] Loyverse, Back Office password recovery: https://help.loyverse.com/help/how-changerecover-your-password
- [S5] Poster knowledge base, POS login: https://knowledge-base.joinposter.com/en/log-in-to-pos-register
- [S6] Tekmetric, Ownership Update: https://support.tekmetric.com/hc/en-us/articles/24816687310743-Tekmetric-Ownership-Update
- [S7] Ascend, Forgot Username or Password: https://help.ascendsoftware.com/hc/en-us/articles/25528816451091-Forgot-Username-or-Password ; Ascend HQ: https://help.ascendrms.com/ascend-hq/access-ascend-hq
- [S8] Habr Q&A, r_keeper manager station login: https://qna.habr.com/q/800893
- [S9] Infostart, full access to a 1C file database: https://infostart.ru/1c/articles/1450338/
- [S10] Habr, 1Cv8.1CD structure: https://habr.com/en/articles/246755
- [S11] KeePass, composite master key: https://keepass.info/help/base/keys.html
- [S12] 1Password, Emergency Kit: https://support.1password.com/emergency-kit/
- [S13] 1Password, Secret Key: https://support.1password.com/secret-key-security/
- [S14] Bitwarden, Recovery Code for Two-Step Login: https://bitwarden.com/help/two-step-recovery-code/
- [S15] Bitwarden, Emergency Access: https://bitwarden.com/help/emergency-access/
- [S16] Microsoft, reset local account password: https://support.microsoft.com/windows/security/change-or-reset-your-local-account-password-in-windows
- [S17] Dell, local account password recovery: https://www.dell.com/support/kbdoc/000132604
- [S18] Dark Reading, Windows 10 security questions abuse: https://www.darkreading.com/endpoint/windows-10-security-questions-prove-easy-for-attackers-to-exploit/d/d-id/1333404
- [S19] CIS benchmark item via Tenable: https://tenable.com/audits/items/CIS_Microsoft_Windows_11_Enterprise_v4.0.0_L1.audit:5fbe18a1057dbc6b11adb2e0542696b1
- [S20] Microsoft, ProtectKeyWithNumericalPassword (divisible by 11, ≤720885): https://msdn.microsoft.com/en-us/library/windows/desktop/aa376467(d=printer,v=vs.85).aspx
- [S21] Discussion of the factor-11 check quoting Microsoft's System Integrity Team blog: https://windows-hexerror.linestarve.com/q/su1390599-the-format-of-the-recovery-password-provided-is-invalid-0x80310035
- [S22] Microsoft, Find your BitLocker recovery key: https://support.microsoft.com/help/4530477
- [S23] Apple, Set up a recovery key: https://support.apple.com/en-us/109345
- [S24] Apple Community, 28-character recovery key threads: https://discussions.apple.com/thread/256096933 ; https://discussions.apple.com/thread/255778579
- [S25] Microsoft, account recovery code: https://support.microsoft.com/en-us/accounts-billing/manage/how-to-get-a-microsoft-account-recovery-code
- [S26] GitHub Docs, 2FA recovery methods: https://docs.github.com/en/authentication/securing-your-account-with-two-factor-authentication-2fa/configuring-two-factor-authentication-recovery-methods
- [S27] NIST SP 800-63B-4, Sec. 4.2 account recovery: https://pages.nist.gov/800-63-4/sp800-63b/events/
- [S28] NIST SP 800-63B-4, Sec. 3 authenticators and throttling: https://pages.nist.gov/800-63-4/sp800-63b/authenticators/
- [S29] Signal blog, Introducing Signal PINs: https://signal.org/blog/signal-pins/
- [S30] 9to5Mac, Signal registration lock and reminder intervals: https://9to5mac.com/2020/05/21/signal-registration-lock/
- [S31] Signal support, Registration Lock and PIN reminders: https://support.signal.org/hc/en-us/articles/360007059792
- [S32] Bailey et al., "I have no idea what they're trying to accomplish", SOUPS 2021: https://www.usenix.org/system/files/soups2021-bailey.pdf (HTML: https://ar5iv.labs.arxiv.org/html/2106.09006)
- [S33] WhatsApp FAQ, two-step verification: https://whatsapp.com/faq/general/26000021?l=en
- [S34] WhatsApp FAQ, email codes and resetting two-step verification: https://faq.whatsapp.com/1082491466048496/?cms_platform=web
- [S35] Sophos SafeGuard Enterprise, Web Helpdesk: https://docs.sophos.com/esg/sgn/8-3/admin/en-us/esg/SafeGuard-Enterprise/concepts/Welcome_WebHelpDesk.html
- [S36] Sophos SafeGuard, recovery for unmanaged endpoints: https://docs.sophos.com/esg/sgn/8-3/admin/en-us/esg/SafeGuard-Enterprise/concepts/Recovery_SAClients.html
- [S37] Check Point R80.30, Remote Help: https://sc1.checkpoint.com/documents/R80.30/WebAdminGuides/EN/CP_R80.30_EndpointSecurity_AdminGuide/remote_help.html
- [S38] Check Point R81.20, Remote Help to FDE users: https://sc1.checkpoint.com/documents/R81.20/SmartEndpoint_OLH/EN/Content/Topics-EPSG-R81.20/Remote-Help-to-FDE-Users.html
- [S39] Microsoft, offline (phone) activation: https://support.microsoft.com/help/950929
- [S40] FBI IC3 PSA on SIM swapping: https://www.ic3.gov/psa/2022/psa220208
- [S41] SecurityWeek and AARP on SIM-swap trends: https://www.securityweek.com/fbi-received-1600-sim-swapping-complaints-2021/amp/ ; https://www.aarp.org/money/scams-fraud/sim-swapping/
- [S42] Crockford Base32: https://www.crockford.com/base32.html

Not verified: iiko, r_keeper, RemOnline and Shopmonkey publish no owner-recovery procedure that I could find. The 2023 SIM-swap figures (1,075 complaints, $48.8M) come from secondary reports of IC3 data. The exact WhatsApp reminder interval comes from a FAQ snippet I could not open.
