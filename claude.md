Sunrex — project rules for Claude

Sunrex is an Android mission alarm clock by the studio Spry (renamed from Runes on Dec 2, 2026).
Store title: "Sunrex: Mission Alarm Clock". Tagline: "The Alarm That Fights Back."
Full plan: https://claude.ai/artifact/TY1AyfjAhD2jTTnXtbCYiC

Read first: docs/CONTEXT.md (status, decisions, lessons) and docs/BRAND.md (mascot and style rules).
Then docs/HANDOFF.md: messages between chat Claude and Claude Code. Check its open requests, and
update it (current state + a dated note) before you end every session.
Start with `python3 .github/sx.py status`. Use sx.py for CI, e2e, PRs, merges and screenshots instead of
writing the gh calls again (docs/CONTEXT.md, "Commands").

The one rule

The alarm must ring every single time, on every phone, including cheap phones with
aggressive battery savers. Reliability beats every feature. Never trade it away.

Product rules

• No ads, ever. No analytics or tracking SDKs.
• One-time unlock later; no subscriptions, no paywall before first use.
• Open the app and set an alarm in under 5 seconds. No sign-up, no onboarding wall.
• Ask only for permissions the alarm truly needs, each explained in one plain sentence.

Tech

• Native Android, Kotlin, Jetpack Compose, Material 3. Single module app.
• minSdk 26, targetSdk = latest stable.
• Schedule with AlarmManager.setAlarmClock() (exact, shows in the status bar).
• Ring via a foreground service + full-screen intent activity that shows over the lock screen.
• Reschedule all alarms on BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED and MY_PACKAGE_REPLACED.
• Store alarms locally with Room. No network access in v1.
• Backup ring: if the ringing service did not start within 60 s of the alarm time, ring again.
• Battery-saver help screen with brand-specific steps (Xiaomi, Samsung, Oppo, Vivo, Realme, Tecno).

Brand

• Colours: maroon #731324, fire orange #FFA227, warm cream. Light and dark mode; the ring screen is always dark.
Orange = press it or it's on, green = passed, coral/red = fix. All values and roles: docs/BRAND.md, "Colours".
• Mascot: Sunrex, a chunky gold-orange meme-style T-rex: deadpan, judgmental, tiny useless arms.
Not cute. Rules and reference images in docs/BRAND.md. Must not resemble Snorlax or a
grumpy alarm clock.
• Voice in UI copy: cheeky, a little rude, never mean.

How to work

• The owner builds from an Android phone. There is no PC and no Android Studio.
• Every change must keep the GitHub Actions workflow green; the APK is downloaded from Actions.
• Work in small steps. Commit after each working step with a clear message.
• Keep token use low: no long explanations, no rewriting files that do not need changes.
• Stop at the end of each milestone and summarise in under 10 lines what to test on the phone.
• Never add a feature that is not in the current milestone.