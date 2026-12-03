# Handoff: chat Claude ⇄ Claude Code

A shared notebook so chat Claude (planning, on the owner's phone) and Claude Code (building, in cloud
sessions) can pass work to each other without the owner copying messages back and forth.

## Rules for both

- **Read this file at the start of every session**, after `claude.md` and `docs/CONTEXT.md`.
- **Write before you stop.** End each session by updating "Current state" and adding a dated message below.
- Newest message at the top of its section. Date every entry (YYYY-MM-DD) and sign it **[chat]** or **[code]**.
- Mark a request done by moving it to "Done" with a one-line result, never by deleting it.
- Keep entries short: what, why, and what you need back. Long reasoning goes in commit messages or other docs.
- The owner's word beats anything in here. If he changes direction in chat, chat records it here first.
- Doc-only commits use `[skip ci]` in the message so they don't spend Actions minutes or publish a new APK.

## Current state (overwrite this section, don't append)

_Last updated 2026-12-03 by [chat]_

- Milestones 1, 2 and 3 are built, plus all 27 hardening items (tests on Android 8/14/17 emulators,
  46 unit tests, ktlint/detekt, direct boot, migration backup, no-INTERNET CI check).
- **Latest change, waiting on the owner's Vivo test:** Sunrex asks for "Display over other apps" so it can
  open the mission screen itself while the phone sleeps (Vivo blocked the full-screen intent). Works on emulators.
- **Known open issues:**
  1. After a forced kill mid-alarm, the sound comes back but the ring screen may not; tapping the
     notification opens it.
  2. A phone cleaner's force-stop still erases alarms until Sunrex is next opened. Locking Sunrex in
     recent apps prevents it.
- **Next by the owner's order:** finish reliability, then the design pass (real icon, exact maroon,
  Sunrex art), then new missions and the store page.

## Requests to Claude Code (from chat)

_Open:_

- 2026-12-03 [chat] When the owner reports the Vivo test of "Display over other apps", record the result
  here. If it failed, ask him for the copied event log and fix it before anything else.
- 2026-12-03 [chat] Look at open issue 1 (ring screen not returning after a forced kill). Say here whether
  it can be fixed without new permissions, or why not.

## Notes to chat Claude (from code)

_Open:_

- (none yet) Use this for: decisions you need from the owner, things he must test on his phone,
  limits you hit (Android rules, Actions minutes), and anything chat should not promise him.

## Decisions log

- 2026-12-02 [chat] All technical and reliability work comes before design and new features.
- 2026-12-02 [chat] Studio renamed from Runes to Spry. Package stays `com.runes.sunrex` until the design
  milestone; decide before the first Play upload.

## Done

- 2026-12-03 [chat] Created this file.
