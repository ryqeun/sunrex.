# Vivo hand test (owner)

One page, top to bottom, on the Vivo. ~20 minutes. Install from the **"latest"** release on GitHub (`sunrex.apk`,
app id `spry.sunrex`). Each step: what to do, what you should see, what to send chat if it's different.
Send chat one message at the end: the step numbers that didn't match + screenshots/"Copy log" text for those.

| # | Do this | You should see | If not, send chat |
|---|---|---|---|
| 0 | **Uninstall the old Sunrex first** (the one from before Dec 4, id `com.runes.sunrex`: a different app now; its alarms don't carry over). Then install `sunrex.apk` from "latest". | One Sunrex icon. | Screenshot of the app list. |
| 1 | Open Sunrex. On each setup page tap the button, allow it on the page that opens, press **Back**. | The next page comes up **by itself**. Vivo order: notifications, full-screen alerts, display over other apps, battery ("App battery usage" → Unrestricted), Vivo's "Display on lock screen" + "Background pop-ups", **"Lock Sunrex in recent apps"** (do it, then "I locked it"), the Vivo steps (tick each, or "I did these"). | Which page didn't move on, and a screenshot of it. |
| 2 | Finish the last step, then run **Test alarm** once. | The alarm list has **no banner at all**. Settings → **Can I ring?**: every row says "Allowed", no "Fix it". | Screenshot of the banner or the row. |
| 3 | Settings → **Something wrong?** → **None of these** → **Copy log**, paste it somewhere. | The top has one "Allowed? …: allowed" line per item. | The whole log text if any line says missing. |
| 4 | Android Settings → Apps → Sunrex → turn **off** "Display over other apps". Back to Sunrex. | **Exactly one** warning (display over other apps), if an alarm is set. Tap "Allow", allow it, Back: banner gone. | Screenshot (count the banners). |
| 5 | Same with Vivo's **"Display on lock screen"** (i Manager / app permissions). | One banner, fix it, gone. | Screenshot. |
| 6 | Close Sunrex from recents, turn **notifications off** for Sunrex, open it. Tap **Skip**. Then allow notifications. Then **Test alarm** → 1 minute, and lock the phone. | The setup asks for notifications only; after Skip the list shows the notifications warning (with an alarm set); allowed → banner gone. The test alarm **rings and the mission shows** on the lock screen. (If Vivo force-closed Sunrex when you swiped it away, a "force-closed" banner shows too: that one is right; tap Fix, lock Sunrex in recents.) | Copy log + what you saw when it was due. |
| 7 | **Test alarm** → 1 minute, lock. When it rings, **turn the phone to landscape**, scroll down to the keypad, solve the 3 sums. | It keeps ringing until solved, then stops. | How it felt (owner decision a: in landscape the sum scrolls out of sight while you type: OK or not?). |
| 8 | **Reboot mid-ring** (BrowserStack can't do this one): **Test alarm** → 1 minute, lock; when it rings hold power → **Restart**. Don't unlock. | After the restart, **before unlocking**, it rings again and shows the mission. | Copy log (after unlocking) + whether it rang before or only after unlocking. |
| 9 | **Test alarm** → 1 minute, lock. While it rings, open **recent apps** and look, then press Home. Solve the mission. Then open recent apps again. | While ringing: **no Sunrex main-screen card** in recent apps (the ring keeps going, the mission comes back). After solving: the Sunrex card is back, still **locked** (if it is not listed, open Sunrex once and look again: it must be listed and still locked). | Screenshot of recent apps while ringing + Copy log. |
| 10 | With Sunrex **locked** in recent apps and an alarm set for later, tap **clear all** in recent apps. Open Sunrex. | No "force-closed" banner, no "Lock Sunrex in recent apps" banner; the alarm is still in the status bar. | Screenshot + Copy log. |
| 11 | Unlock Sunrex in recent apps, set an alarm for later, **clear all**. Open Sunrex. | If Vivo force-closed it: the "force-closed" warning, and a line to see the rest: "Lock Sunrex in recent apps" is among them; the alarm is armed again. Lock it again, tap "I locked it". | Screenshot + Copy log. |

Done? Send chat: "Vivo test: all OK" or the step numbers that differed, with the screenshots/logs above.

Also waiting for you (not phone steps): the two UI decisions (a: landscape keypad, step 7; b: was the private-space
"force-closed" wording, now fixed by CORE-27: a locked private space no longer shows that banner).

## Standby test (decides issue #7): two nights, about 3 minutes of work

Does the quiet "Next alarm" notification keep Sunrex alive on this Vivo, or is it not needed?

1. First install the newest `sunrex.apk` from "latest". Then open the `sunrex.` repo, switch to the branch `tmp/standby-ab-apks`, tap `sunrex-standby-off.apk`, then **Download**. Install it over
   Sunrex (your alarms stay).
2. Check the notification shade: there is **no** "Next alarm" notification. That is the test.
3. Set your normal morning alarm. Leave Sunrex closed and use the phone as usual. Don't change any battery setting.
4. Morning 1: did it ring on time? Morning 2: did it ring on time?
5. Keep a second alarm (the phone's own clock) 10 minutes later on both mornings, just in case.
6. Install `sunrex.apk` from the "latest" release again.
7. Tell chat "standby test: rang both mornings" or "missed one", plus Settings → **Something wrong?** → **None of these** → **Copy log** if it missed.

Rang both mornings: drop the service. Missed one: keep it.
