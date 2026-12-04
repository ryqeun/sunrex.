# Vivo hand test (owner)

One page, top to bottom, on the Vivo. ~20 minutes. Install from the **"latest"** release on GitHub (`sunrex.apk`,
app id `spry.sunrex`). Each step: what to do, what you should see, what to send chat if it's different.
Send chat one message at the end: the step numbers that didn't match + screenshots/"Copy log" text for those.

| # | Do this | You should see | If not, send chat |
|---|---|---|---|
| 0 | **Uninstall the old Sunrex first** (the one from before Dec 4, id `com.runes.sunrex`: a different app now; its alarms don't carry over). Then install `sunrex.apk` from "latest". | One Sunrex icon. | Screenshot of the app list. |
| 1 | Open Sunrex. On each setup page tap the button, allow it on the page that opens, press **Back**. | The next page comes up **by itself**. Vivo order: notifications, full-screen alerts, display over other apps, battery ("App battery usage" → Unrestricted), Vivo's "Display on lock screen" + "Background pop-ups", the Vivo steps card ("I did these"), then the test alarm. | Which page didn't move on, and a screenshot of it. |
| 2 | Finish the last step. | The alarm list has **no banner at all**. Settings: every row says "Allowed", no "Fix it". | Screenshot of the banner or the row. |
| 3 | Settings → **Copy log**, paste it somewhere. | The top has one "Allowed? …: allowed" line per item. | The whole log text if any line says missing. |
| 4 | Android Settings → Apps → Sunrex → turn **off** "Display over other apps". Back to Sunrex. | **Exactly one** banner (display over other apps). Tap "Allow", allow it, Back: banner gone. | Screenshot (count the banners). |
| 5 | Same with Vivo's **"Display on lock screen"** (i Manager / app permissions). | One banner, fix it, gone. | Screenshot. |
| 6 | Close Sunrex from recents, turn **notifications off** for Sunrex, open it. Tap **Skip**. Then allow notifications. Then "Test alarm in 1 minute" and lock the phone. | The setup asks for notifications only; after Skip the list shows the notifications banner; allowed → banner gone. The test alarm **rings and the mission shows** on the lock screen. (If Vivo force-closed Sunrex when you swiped it away, a "force-closed" banner shows too: that one is right; tap Fix, lock Sunrex in recents.) | Copy log + what you saw when it was due. |
| 7 | "Test alarm in 1 minute", lock. When it rings, **turn the phone to landscape**, scroll down to the keypad, solve the 3 sums. | It keeps ringing until solved, then stops. | How it felt (owner decision a: in landscape the sum scrolls out of sight while you type: OK or not?). |
| 8 | **Reboot mid-ring** (BrowserStack can't do this one): "Test alarm in 1 minute", lock; when it rings hold power → **Restart**. Don't unlock. | After the restart, **before unlocking**, it rings again and shows the mission. | Copy log (after unlocking) + whether it rang before or only after unlocking. |

Done? Send chat: "Vivo test: all OK" or the step numbers that differed, with the screenshots/logs above.

Also waiting for you (not phone steps): the two UI decisions (a: landscape keypad, step 7; b: was the private-space
"force-closed" wording, now fixed by CORE-27: a locked private space no longer shows that banner).
