# First Play release checklist (Dec 17 2026)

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

- [ ] **Owner:** host `docs/PRIVACY.md` at a public URL and give it to chat.
- [ ] **Owner:** give the public support email (the Spry Gmail).
- [ ] **Code:** set `PrivacyPolicy.URL` (`ui/PrivacyPolicy.kt`) and `ReportProblem.SUPPORT_EMAIL` (`ui/ReportProblem.kt`),
      then re-check `docs/DATA_SAFETY.md`'s "verify" note on Report a problem (issue #8).

## 3. Open decisions before the first upload

- [ ] **Owner:** issue #7, keep or drop the standby "Next alarm" service (`systemExempted`). Needs the real-phone A/B
      in `docs/VIVO-TEST.md`. The `PLAY_POLICY.md` text for it stays unpasted until then.
- [ ] **Owner:** VIVO-TEST steps 9 to 11 on the Vivo (recent apps while ringing; clear all with Sunrex locked and unlocked).
- [ ] **Owner:** A3, after a ring the app can land on the home screen instead of the alarm list (seen on a Galaxy S24,
      Dec 17). Keep as is, or ask code for the UI-side fix (reopen the list after a ring).
- [ ] **Owner:** issues #9 and #10: read code's comments, close or ask for fixes.
- [ ] **Owner:** launch gate from the plan: rings every morning on 4 different phones for a week.

## 4. Build (code, then owner)

- [ ] **Code:** merge-ready main with a green full e2e (all shards, API 26/34/37).
- [ ] **Code:** `docs/RELEASE_NOTES.txt` says what's new in one or two lines (Play shows it to testers).
- [ ] CI's `play.yml` attaches `sunrex-play.aab` (signed with the upload key) and its mapping file to the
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
- [ ] Graphics: 512 px icon, 1024 x 500 feature graphic, 2 to 8 phone screenshots (`docs/STORE_LISTING.md` lists which).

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
