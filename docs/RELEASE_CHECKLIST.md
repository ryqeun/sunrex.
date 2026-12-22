# First Play release checklist (updated Dec 22 2026)

In order. **Owner** = only the owner can do it (accounts, keys, money, publishing). **Code** = a Claude Code session can
do it once the owner's step before it is done. Tick in a PR; never publish from this list without the owner's yes.

## 1. Keys and accounts (owner)

- [ ] **Owner:** delete the plain copy of the upload key from Google Drive (and from Drive's trash). The key belongs only
      in the `UPLOAD_KEYSTORE_B64` secret and one encrypted offline backup.
- [ ] **Owner:** create the Play Console developer account under the public Spry studio Gmail, developer name **Spry**.
      One-time fee; identity check can take days.
- [ ] **Owner:** when creating the app, keep **Play App Signing** on (Google holds the app signing key; ours is only the
      upload key, so a lost upload key can be reset). Check it under Setup → App signing after the first upload.

## 2. Two values the app still lacks (owner gives, code fills)

- [ ] **Owner:** host the privacy page (steps below, about 5 minutes on the phone) and give chat its address.
- [ ] **Owner:** give the public support email (the Spry Gmail).

  **Hosting the privacy page, free, on your phone.** It gets its own small public repo on purpose: the address keeps
  working if `sunrex.` goes private later (free GitHub Pages only works on public repos), and these docs stay off the web page.
  1. In the browser: github.com → **+** → **New repository**. Name `sunrex-privacy`, **Public**, tap **Create repository**.
  2. In the `sunrex.` repo open `docs/privacy/index.html` and tap the **copy** icon.
  3. In `sunrex-privacy`: **creating a new file**. Name it `index.html`, paste, and replace both `SUPPORT_EMAIL_HERE`
     with the Spry address. **Commit changes**.
  4. `sunrex-privacy` → **Settings** → **Pages** → Source **Deploy from a branch**, Branch **main**, folder **/ (root)** → **Save**.
  5. Wait two minutes, then open `https://ryqeun.github.io/sunrex-privacy/`. If the page shows, send chat that address
     and the email.
- [ ] **Code:** set `PrivacyPolicy.URL` (`ui/PrivacyPolicy.kt`) and `ReportProblem.SUPPORT_EMAIL` (`ui/ReportProblem.kt`),
      then re-check `docs/DATA_SAFETY.md`'s "verify" note on Report a problem (issue #8).

## 3. Open decisions before the first upload

- [ ] **Owner:** issue #7, keep or drop the standby "Next alarm" service (`systemExempted`). Two nights on the Vivo
      decide it: "Standby test" in `docs/VIVO-TEST.md`. The `PLAY_POLICY.md` text for it stays unpasted until then.
- [ ] **Owner:** VIVO-TEST steps 9 to 11 on the Vivo (recent apps while ringing; clear all with Sunrex locked and unlocked).
- [x] After a ring the alarm list opens (A3, PR #14, checked on a Galaxy S24).
- [x] Issue #9 closed (fixed and tested). Issue #10 stays open until a real Android 18 phone can be tried.
- [ ] **Owner:** launch gate from the plan: rings every morning on 4 different phones for a week.

## 4. Build (code, then owner)

- [x] **Code:** merge-ready main with a green full e2e (all shards, API 26/34/37).
- [x] **Code:** `docs/RELEASE_NOTES.txt` says what's new in one or two lines (Play shows it to testers).
- [x] CI's `play.yml` attaches `sunrex-play.aab` (signed with the upload key) and its mapping file to the
      **play-bundle** release on every push to main. Check its date is after the last merge.
- [ ] **Owner:** the very first upload is by hand: Play Console → Testing → Internal testing → Create release → upload
      `sunrex-play.aab` from the play-bundle release. (The API can't create an app.) Upload the mapping file under
      App bundle explorer → Downloads → ReTrace mapping file, so crash reports are readable.
- [ ] **Owner (optional):** add the `PLAY_SA_JSON` secret so later builds go to internal testing by themselves.

## 5. Play Console forms (owner pastes, texts are ready)

- [ ] Main store listing: `docs/STORE_LISTING.md` (name, short and full description, category, graphics list).
- [ ] App content: privacy policy URL, Ads = No, App access = no login, Target audience = 13+, Data safety and content
      rating from `docs/DATA_SAFETY.md`.
- [ ] Permission and foreground-service declarations from `docs/PLAY_POLICY.md` (with a short screen recording of a
      ring over the lock screen, the mission and the sound stopping).
- [ ] **Owner:** upload the graphics from `docs/store/` (icon, feature graphic, six phone screenshots, all at Play's sizes).

## 6. Testing tracks (owner)

- [ ] Internal testing with the owner's 4 phones first; then a closed test. New personal developer accounts must run a
      closed test with at least 12 testers for 14 days before production access (check Play's current rule).
- [ ] Production: only after the closed test and the launch gate. Staged rollout (e.g. 20 %) is safest.

## What was tested on real phones (BrowserStack, Dec 17 2026, release APK from "latest" 2026-12-12)

| Phone | Android | Rang with screen off | Over lock screen | Back blocked | Wrong answer kept progress | 3/3 stopped it |
|---|---|---|---|---|---|---|
| Galaxy S24 | 16 | yes, on the minute | yes | yes | yes | yes, landed on home screen (A3) |
| Pixel 9 | 17 | yes | yes | yes | not tried | yes, alarm list |
| OnePlus 13R | 15 | yes | yes | yes | not tried | yes, alarm list |
| Galaxy S20 | 10 | yes | yes | yes | not tried | yes |

Not covered: reboot and Doze on real phones (the tool can't reboot), Xiaomi, Vivo and Oppo (not on the plan), several
mornings in a row. The emulator e2e covers reboot and Doze on API 26/34/37.
