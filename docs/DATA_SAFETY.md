# Play Console answers: Data safety and content rating

Exact answers for the forms, based on the code as of 3 December 2026 (no INTERNET permission, no SDKs that send data,
backup limited to the alarm database). Re-check if a network library or permission is ever added.

## Data safety (Play Console → App content → Data safety)

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| (Then the form skips the data-type questions.) Is all of the user data collected by your app encrypted in transit? | Not asked once "No" is chosen; if shown: **No data is transmitted** |
| Do you provide a way for users to request that their data be deleted? | Not asked once "No" is chosen; deletion is described in the privacy policy (clear storage / uninstall) |
| Privacy policy URL | The page chat hosts with the text of `docs/PRIVACY.md` (also opened from Settings → About and privacy: `PrivacyPolicy.URL`, empty until set) |

Why "No" is right:
- Data that never leaves the device isn't "collected" in Play's meaning: alarms, the log and counters stay on the phone.
- "Copy log" / "Report a problem" go through the user's own clipboard or share sheet, one report at a time,
  started by the user: that is user-initiated sharing to an app they pick, not collection by Sunrex.
  **Verify once `ReportProblem.SUPPORT_EMAIL` is set** (issue #8): with the studio address prefilled, the report goes
  to the developer by default; check Play's current wording on user-initiated transfers to the developer before
  keeping "No".
- Android Auto Backup of the alarm database goes to the user's Google account under Android's control, which Play
  exempts from the form.

## Other App content items

| Item | Answer |
|---|---|
| Ads | **No**, the app contains no ads |
| App access | **All functionality is available without special access** (no login) |
| Target audience | **13 and older** (do not tick under-13 ages: it pulls in the Families policy for no benefit) |
| News app | No |
| Government app | No |
| Financial features | None |
| Health app | No |
| Permission declarations | Texts in `docs/PLAY_POLICY.md` (11 permissions since PERMS-1, 2026-12-04: no battery-optimisation request) |

## Content rating (IARC questionnaire)

- Email: the public studio address. Category: **"All other app types"** (utility / productivity).
- Violence: No. Fear / horror: No. Sexuality or nudity: No. Language (profanity, crude humour): No.
  Controlled substances (drugs, alcohol, tobacco): No. Gambling or simulated gambling: No.
- Does the app let users interact or exchange content with each other? **No**.
- Does it share the user's current location with other users? **No**.
- Does it allow users to buy digital goods? **No**.
- Does it contain unrestricted web access (browser, search)? **No**.
- Is it a web browser or search engine? **No**.
- Expected result: **Everyone / PEGI 3 / USK 0**.
