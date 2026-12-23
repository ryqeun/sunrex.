# Google Play store listing (updated Dec 23 2026)

Text to paste into Play Console → Grow → Store presence → Main store listing. Every line is true for the code on
`main` as of Dec 23, 2026 (sums, shake, memory and typing missions, no billing, no INTERNET permission). Re-check before pasting if a
mission, a paid unlock or a network library has been added since.

## App name (30 max)

`Sunrex: Mission Alarm Clock` (27)

## Short description (80 max)

`The alarm that fights back. Solve sums to shut it up. No ads, no sign-in.` (73)

Spare: `Mission alarm clock: solve sums to stop it. No ads, no account, no internet.` (76)

## Full description (4000 max)

```
Sunrex is an alarm clock with a grudge. When it rings, you don't get a Stop button. You get maths.

SOLVE IT TO STOP IT
• Three quick sums stand between you and silence. Or pick another fight: shake the phone, remember which tiles lit up, type a sentence, or let Sunrex surprise you.
• Easy, normal or hard, for each alarm.
• Wrong answer? "Nice try." You get a fresh sum, and your progress stays.
• The Back button doesn't get you out.
• Close the screen and Sunrex keeps ringing and calls you back to finish.

STILL UP?
A few minutes after you solve it, Sunrex checks on you. No answer within a minute and the alarm starts again, mission included. You can switch this off for any alarm.

SNOOZE, IF YOU MUST
Snooze is off by default. Turn it on per alarm and each snooze costs you one sum. Stopping for good still takes the full mission.

BUILT TO ACTUALLY RING
• Uses Android's own alarm clock scheduling, so it rings on the minute.
• Rings over the lock screen, with the screen off.
• Sets itself up again after a restart, a time change or an update.
• A setup guide for Samsung, Xiaomi, Vivo, Oppo, realme, OnePlus, Tecno, Infinix, Huawei and Honor walks you through the battery settings that kill alarms.
• A test alarm, in 10 seconds or a minute, tells you what your phone really did before you trust it with a real morning.
• If your phone hid the alarm screen or closed Sunrex, the app tells you and shows how to fix it.

YOUR ALARMS
• Repeat on any days, or once. Skip the next ring without turning the alarm off.
• Three built-in sounds (beeps, siren, rising chimes) or any ringtone on your phone.
• Volume that rises so it starts kind and ends loud, in ten seconds or a whole minute.
• Going away? Repeating alarms stay quiet and come back by themselves.
• Quick naps: ring me in 10, 20, 30 or 60 minutes.
• Your mornings: how many in a row, your best run, and how fast you get up.
• Labels, so 6:00 knows it's for the gym.
• Light mode, dark mode, or whatever your phone does.

NO NONSENSE
• No ads.
• No account and no sign-in.
• No internet permission: Sunrex can't send anything anywhere. Your alarms stay on your phone.

Sunrex, the tiny-armed T-rex, can't reach the snooze button either. He's not sorry.
```

(About 1,700 characters. Room to add a line per new mission later.)

## Other listing fields

| Field | Value |
|---|---|
| App category | **Tools** (Play files most alarm clocks there; Lifestyle is the other choice) |
| Tags | Alarm clock, Productivity |
| Contact email | The public Spry studio Gmail (owner sets it; same address as `ReportProblem.SUPPORT_EMAIL`) |
| Website | Optional; leave empty until there is one |
| Privacy policy | The hosted copy of `docs/privacy/index.html` (same URL as `PrivacyPolicy.URL`) |
| Ads | No (see `docs/DATA_SAFETY.md`) |
| Data safety / content rating / declarations | `docs/DATA_SAFETY.md` and `docs/PLAY_POLICY.md` |

## Graphics Play asks for

All ready in `docs/store/` (made by `docs/store/make.py`; re-run it after a UI change). Upload the screenshots in this order:

| Asset | Size | File |
|---|---|---|
| App icon | 512 x 512 PNG, 32-bit | `docs/store/icon-512.png` |
| Feature graphic | 1024 x 500 PNG | `docs/store/feature-graphic-1024x500.png` |
| Screenshot 1: "No Stop button. You get maths." | 1080 x 2400 | `docs/store/phone-1-ring.png` |
| Screenshot 2: "Wrong? Nice try. Have a fresh one." | 1080 x 2400 | `docs/store/phone-2-ring-wrong.png` |
| Screenshot 3: "Loud alarms. Zero ads." | 1080 x 2400 | `docs/store/phone-3-home.png` |
| Screenshot 4: "You pick the time. I pick the fight." | 1080 x 2400 | `docs/store/phone-4-editor.png` |
| Screenshot 5: "Back in bed? I do check." | 1080 x 2400 | `docs/store/phone-5-still-up.png` |
| Screenshot 6: "Teach your phone not to mute me." | 1080 x 2400 | `docs/store/phone-6-guide.png` |

Don't use screenshots that show the "Battery optimization is still on" banner: reviewers read it as a bug.
