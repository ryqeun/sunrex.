# Google Play store listing (draft, Dec 17 2026)

Text to paste into Play Console → Grow → Store presence → Main store listing. Every line is true for the code on
`main` as of Dec 17, 2026 (math mission only, no billing, no INTERNET permission). Re-check before pasting if a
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
• Three quick sums stand between you and silence.
• Wrong answer? "Nice try." You get a fresh sum, and your progress stays.
• The Back button doesn't get you out.
• Close the screen and Sunrex keeps ringing and calls you back to finish.

STILL UP?
A few minutes after you solve it, Sunrex checks on you. No answer within a minute and the alarm starts again, sums included.

SNOOZE, IF YOU MUST
Snooze is off by default. Turn it on per alarm and each snooze costs you one sum. Stopping for good still takes the full mission.

BUILT TO ACTUALLY RING
• Uses Android's own alarm clock scheduling, so it rings on the minute.
• Rings over the lock screen, with the screen off.
• Sets itself up again after a restart, a time change or an update.
• A setup guide for Samsung, Xiaomi, Vivo, Oppo, realme, OnePlus, Tecno, Infinix, Huawei and Honor walks you through the battery settings that kill alarms.
• "Test alarm in 1 minute" lets you check it on your phone before you trust it with a real morning.
• If your phone hid the alarm screen or closed Sunrex, the app tells you and shows how to fix it.

YOUR ALARMS
• Repeat on any days, or once. Skip the next ring without turning the alarm off.
• Three built-in sounds (beeps, siren, rising chimes) or any ringtone on your phone.
• Volume that rises so it starts kind and ends loud.
• Labels, so 6:00 knows it's for the gym.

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
| Privacy policy | The hosted copy of `docs/PRIVACY.md` (same URL as `PrivacyPolicy.URL`) |
| Ads | No (see `docs/DATA_SAFETY.md`) |
| Data safety / content rating / declarations | `docs/DATA_SAFETY.md` and `docs/PLAY_POLICY.md` |

## Graphics Play asks for

| Asset | Size | Suggestion |
|---|---|---|
| App icon | 512 x 512 PNG, 32-bit | From `docs/brand/app-icon/` |
| Feature graphic | 1024 x 500 PNG/JPG | Crop of `docs/brand/12-header-x-1500x500.png` (wordmark + tagline + roaring Sunrex), keep text away from the edges |
| Phone screenshots | 2 to 8, 9:16 or 16:9, 320 to 3840 px | 1. The mission over the lock screen ("Solve 3 to shut me up"). 2. "Nice try. Wrong." 3. Alarm list with "Rings in X h Y min". 4. Alarm editor (sound, snooze, days). 5. "Still up?" screen. 6. Setup guide for a phone brand. Take them on a real phone at 1080 x 2400; add one short caption each in the brand voice. |

Don't use screenshots that show the "Battery optimization is still on" banner: reviewers read it as a bug.
