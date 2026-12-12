# Owner access recovery: the pragmatist's position (TW-41, round 1)

Role: product, operations and cost. The question I ask of every mechanism: will a one-to-five-person bike and scooter workshop actually use it during a season, and can this team build and run it without a server?

## Summary

1. **Build now (about 4–5 days):** a paper recovery code of 16 digits, shown once at first run and on demand, typed back once to confirm, printable. Using it replaces the owner's PIN and leaves a visible trace. Existing installations get a one-time prompt to create one.
2. **Keep and promote the second owner.** It is the cheapest recovery there is, and in family workshops the second owner usually already exists: a spouse, partner or co-owner.
3. **Last line for the first workshop is us, not email or SMS.** Write a support runbook: a remote session and a scripted reset of the owner PIN in the SQLite file. It costs nothing to build, and the threat model already admits that anyone with file access can do it anyway.
4. **Email and SMS wait for the cloud phase.** Email needs a relay server we run, a sending domain, and a personal-data compliance setup per country. SMS for a few recoveries a year costs thousands of roubles or tenge a month in sender-ID fees, and NIST classes it as a restricted authenticator.
5. **The periodic code check is a cheap follow-up.** It should be rare (Signal-style growing intervals up to about 90 days), shown only at owner sign-in, and skippable. It should not block #41.

## What the real workshop will do

Assumptions, from the product context and common sense rather than data: one Windows PC at the front desk, often a single shared Windows account, a receipt or A4 printer for order documents, internet over Wi-Fi or a mobile router that drops now and then. The owner is also a mechanic. Nobody holds an IT role.

- **The paper code will end up in the drawer under the PC or taped inside a cupboard.** In a shared workshop the people most likely to find it are the employees. So the design has to assume the code will eventually be seen, and make its misuse *visible* rather than impossible: using the code changes the owner's PIN, so the real owner finds their PIN no longer works the next morning. The app also shows "The recovery code was used on <date>" at the next owner sign-in and records it in the staff history. Regeneration invalidates the old code. That is enough for a team of five people who know each other.
- **Over a season the paper gets lost.** Microsoft's own IT department found BitLocker recovery-key requests to be its second most common helpdesk call, about an hour each ([Microsoft IT Showcase](https://microsoft.com/en-us/itshowcase/self-service-bitlocker-recovery-key-tools-enhance-security-and-reduce-costs)). That was a company with an IT department. A workshop owner will lose the sheet at least as often. So the code can only be layer one, and we need a last line that does not depend on the sheet.
- **Internet is not there when you need it most.** Recovery happens at 9 a.m. with a customer waiting. Anything that needs the network at that moment (an email code, an SMS) fails exactly when the router is down. Offline layers must come first.
- **Keyboard layout is the silent killer.** Russian-speaking workshops switch between Russian and English keyboard layouts all day. A code with Latin letters, typed while the layout is Russian, produces Cyrillic garbage, and the owner concludes that "the code doesn't work". **Digits only** avoid this entirely and work on the numeric keypad the PIN already uses.

## Recovery code format

- **16 digits in four groups of four:** `4821 0937 5512 6604`. That is 15 random digits plus one check digit (Luhn or mod-10), about 50 bits. The check digit catches a mistyped or misread digit before the attempt counts against the lockout.
- **Is 50 bits enough?** Online guessing goes through the existing five-tries-then-lockout rule: hopeless for an attacker. Offline, against a BCrypt hash, 10^15 values are out of reach. And the threat model (ADR 0010) already concedes that file access means editing the tables directly, so more bits buy nothing.
- **Show it once with a print button.** The printed sheet carries the workshop name, the date, the code and two lines of instruction: "Keep this at home with your documents, not at the PC. It resets the owner's PIN." Ask the owner to type the code back once before finishing setup. This is the cheapest check that the code was really written down.
- **Words versus digits:** word lists (BIP-39 style) need a separate list for each language, have the keyboard-layout problem in Russian, and are harder to read over the phone in a mixed RU/EN market. Digits are universal.

## Email and SMS: what they actually cost

**Email from a desktop app without our own server is not viable.** Every transactional provider authenticates with an API key or SMTP credentials. Shipped inside the installer, that key can be pulled out of the jar and used to send spam in our name, which gets the account suspended. A safe design needs a small relay that we host, which holds the key and rate-limits per installation. That is the cloud phase. What it would take:

| Item | Facts | Source |
|---|---|---|
| Postmark | Free plan with 100 emails a month, no overage; next tier is $15/month for 10,000 | [Postmark pricing](https://postmarkapp.com/pricing) |
| Amazon SES | $0.10 per 1,000; new accounts start in a sandbox (only verified recipients, 200/day); production access needs a use-case review and SPF/DKIM/DMARC | [AWS SES pricing](https://aws.amazon.com/ses/pricing/), [AWS Builder Center](https://builder.aws.com/content/3Gubvy72jmeLSzktz28x7ZwYrEh/amazon-ses-pricing-plans-are-here-what-actually-changes-for-your-sending-architecture) |
| SendGrid | Free plan retired in May 2025; Essentials from $19.95/month | [Twilio changelog](https://www.twilio.com/en-us/changelog/sendgrid-free-plan), [pricing](https://www.twilio.com/en-us/pricing/email-api) |
| Mailgun | Free plan with 100 emails a day, one domain | [Mailgun pricing](https://mailgun.com/pricing) |
| Yandex Cloud Postbox | First 2,000 emails a month free; starting quota 200 a day; data in Russia | [Postbox pricing](https://yandex.cloud/en/docs/postbox/pricing) |

Volume is not the problem: recovery mail is a few messages a year. The work is a sending domain with SPF, DKIM and DMARC (Mail.ru rejects mail whose sender domain fails DKIM/SPF authentication, per [GetResponse](https://www.getresponse.com/ru/blog/dkim-spf-mail-ru), and Gmail has rejected non-compliant mail since November 2025, per [SendPulse](https://sendpulse.com/ru/blog/gmail-yahoo-sending-requirements)). On top of that come provider sign-up reviews, and the fact that several US SaaS vendors have stopped serving customers in Russia and Belarus ([Help Scout](https://docs.helpscout.com/article/1589-restricted-access-for-russia-and-belarus), [Sentry](https://intercom.help/sentryio/en/articles/13964968)). Realistically that means two providers: Yandex Postbox or Unisender for RU, and Postmark or SES for everyone else.

**Personal data turns this into a compliance project.** While the owner's email sits only in the workshop's own SQLite file, the workshop processes its own data and we are not involved. Once our relay receives it, we become an operator or processor:

- **Russia, 152-FZ art. 18(5):** initial collection of Russian citizens' data in databases located in Russia. Fines reach 6 million roubles for a first offence and 18 million for a repeat ([Unisender](https://www.unisender.com/ru/blog/otvetstvennost-za-personalnye-dannye-trebovaniya-k-lokalizacii/), [Kontur](https://kontur.ru/kedo/spravka/53645-shtrafy_za_narushenie_zakona_o_pd)).
- **Kazakhstan, Law 94-V art. 12:** storage in a database located in Kazakhstan ([GSE](https://www.gse.kz/en/blog/personal-data-storage-kazakhstan), [AmCham KZ](https://amcham.kz/wp-content/uploads/2026/05/2026-05-15_AmCham_DataLocalization_Issue-Brief_ENG_v5.pdf)).
- **Belarus, Law 99-Z:** cross-border transfer rules and the operator register ([pravo.by](https://pravo.by/novosti/obshchestvenno-politicheskie-i-v-oblasti-prava/2023/october/75676/)).
- **GDPR / UK GDPR:** a privacy notice and a data processing agreement with the provider.

That means three storage locations and four legal texts for a feature used a few times a year. It belongs with the cloud account, which needs all of this anyway.

**SMS is worse on every axis.**

- **Russia:** SMS.ru charges about 8.4 roubles per message, plus a monthly fee for the sender name with *each* operator: MTS 3,000, MegaFon 2,550, Beeline 2,080 roubles ([SMS.ru prices](https://sms.ru/price)).
- **Kazakhstan:** Beeline has charged 13,000 tenge a month per sender name since June 2025 ([SMSCentre](https://smscentre.com/news/349/menyayutsya-usloviya-raboty-na-otpravku-sms-soobschenii-v-set-operatora-bilain-kazahstan)).
- **Belarus:** registration takes about three weeks ([BulkGate](https://help.bulkgate.com/docs/en/text-sender-registration-belarus.html)).
- **Security:** NIST SP 800-63B-4 classes PSTN/SMS out-of-band authentication as *restricted* because of SIM swap and number porting ([NIST SP 800-63B-4](https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.800-63B-4.pdf)).

Paying around 7,500 roubles a month to recover a handful of owners a year is not defensible. Drop SMS from the plan.

## The real last line: us, by hand, then a signed unlock

Today the threat model says anyone with the data folder can edit `user_accounts`. Our support can do the same thing deliberately:

- **First workshop (we know the owner personally):** a runbook in `tw-docs`. Connect by remote desktop, close the app, back up the database, set a new BCrypt hash for the owner with a small script (or a hidden maintenance command that only works with the app stopped), and record it. Expected cost: about 30–60 minutes per call, the same order as Microsoft's BitLocker calls. If 5% of owners lock themselves out each season, 100 workshops mean about 5 calls a season (assumption). That is cheap.
- **Workshops 2 to N (strangers):** our risk becomes *who is calling*, not the code. Here an offline **challenge-response unlock** fits. The app shows a short challenge (installation ID and a nonce), the owner sends it to support through any messenger, and we answer with an unlock token signed with our private key. The app checks it with the public key built into the app. No server, no personal data stored by us, works offline at the workshop. Identity check stays human: workshop details, a call to the number on the contract. Roughly 2–3 days including a signing CLI for us. Build it when the second unknown workshop signs up, not for #41.

## Periodic code check

Signal reminds users of their PIN on growing intervals (launch reports: 12 h, 1, 3, 7, 14 days, then rarer; [Signal support](https://support.signal.org/hc/en-us/articles/360007059792), [Signal blog](https://signal.org/blog/signal-pins/)). In a survey of 235 users, about 76% verified when prompted, about 23% turned reminders off, and only a quarter of those did so because the reminders were annoying ([Bailey et al., SOUPS 2021](https://ar5iv.labs.arxiv.org/html/2106.09006)). So the idea works, with these limits for a workshop:

- Ask only right after an owner signs in, never in the middle of taking an order. Schedule: 7 days after creation, then 30, then every 90 days. "Remind me tomorrow" is always available. Never more than once a day.
- The prompt is part of Twister's own sign-in flow, so it does not teach people to type secrets into random pop-ups. It must never come from a notification.
- If the owner says "I lost it", offer regeneration after re-entering the PIN.
- Cost about 1 day. A follow-up issue, not a blocker for #41.

## Work estimate

| Piece | When | Days |
|---|---|---|
| Code generation, BCrypt-hashed storage, print sheet, type-back confirmation at first run | #41 | 1.5 |
| "Forgot PIN" on sign-in: code entry with check digit and lockout, new PIN, code invalidated and regenerated | #41 | 1.5 |
| Trace: "code used on…" notice and staff history entry | #41 | 0.5 |
| Regenerate code after PIN re-entry; prompt on existing installations | #41 | 1 |
| Support runbook and reset script | #41 | 0.5 |
| Periodic check | follow-up | 1 |
| Signed challenge-response unlock and signing CLI | follow-up, before workshop 2 | 2–3 |
| Email recovery via our relay, two providers, DNS, privacy texts | cloud phase | 6–10 plus legal |
| SMS | never for recovery | 0 |

ADR: amend ADR 0010 with the recovery code, its trace, and the statement that vendor-assisted reset is the last line until the cloud phase.

## Sources

- Postmark pricing: https://postmarkapp.com/pricing
- Amazon SES pricing: https://aws.amazon.com/ses/pricing/ ; sandbox and production access: https://builder.aws.com/content/3Gubvy72jmeLSzktz28x7ZwYrEh/amazon-ses-pricing-plans-are-here-what-actually-changes-for-your-sending-architecture
- SendGrid free plan retirement: https://www.twilio.com/en-us/changelog/sendgrid-free-plan ; pricing: https://www.twilio.com/en-us/pricing/email-api
- Mailgun pricing: https://mailgun.com/pricing
- Yandex Cloud Postbox pricing: https://yandex.cloud/en/docs/postbox/pricing
- Mail.ru DKIM/SPF rules: https://www.getresponse.com/ru/blog/dkim-spf-mail-ru ; Gmail/Yahoo requirements: https://sendpulse.com/ru/blog/gmail-yahoo-sending-requirements
- Service restrictions for RU/BY: https://docs.helpscout.com/article/1589-restricted-access-for-russia-and-belarus ; https://intercom.help/sentryio/en/articles/13964968
- 152-FZ localisation and fines: https://www.unisender.com/ru/blog/otvetstvennost-za-personalnye-dannye-trebovaniya-k-lokalizacii/ ; https://kontur.ru/kedo/spravka/53645-shtrafy_za_narushenie_zakona_o_pd
- Kazakhstan localisation: https://www.gse.kz/en/blog/personal-data-storage-kazakhstan ; https://amcham.kz/wp-content/uploads/2026/05/2026-05-15_AmCham_DataLocalization_Issue-Brief_ENG_v5.pdf
- Belarus 99-Z operator register: https://pravo.by/novosti/obshchestvenno-politicheskie-i-v-oblasti-prava/2023/october/75676/
- SMS.ru prices and sender-name fees: https://sms.ru/price
- Beeline KZ sender-name fee: https://smscentre.com/news/349/menyayutsya-usloviya-raboty-na-otpravku-sms-soobschenii-v-set-operatora-bilain-kazahstan
- Belarus sender-ID registration: https://help.bulkgate.com/docs/en/text-sender-registration-belarus.html
- NIST SP 800-63B-4: https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.800-63B-4.pdf
- Microsoft BitLocker recovery helpdesk load: https://microsoft.com/en-us/itshowcase/self-service-bitlocker-recovery-key-tools-enhance-security-and-reduce-costs
- Signal PIN reminders: https://support.signal.org/hc/en-us/articles/360007059792 ; https://signal.org/blog/signal-pins/
- Bailey et al., Signal PINs user study (SOUPS 2021): https://ar5iv.labs.arxiv.org/html/2106.09006
