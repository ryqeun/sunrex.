# Sunrex app icon: the ROAR (ready, not yet in the app)

Decided Dec 2, 2026: the app icon shows Sunrex's unhinged roar (it says "alarm" at a glance and stands out on a
home screen), while the profile picture (`docs/brand/07-pfp.png`) keeps the deadpan stare. Same character, two faces.

Made from `source-roar-chatgpt.png`: Sunrex and his sound lines were cut out, scaled so the face sits inside Android's
adaptive-icon safe zone (centre 66 of 108 dp), and placed on a generated maroon `#6B1E2E` + gold `#F5A623` glow.

- `res/`: drop-in Android resources. Adaptive icon with background, foreground and monochrome (Android 13+ themed
  icons: eyes and open mouth cut out) layers for every density, plus `mipmap-anydpi-v26/ic_launcher.xml` and
  `ic_launcher_round.xml`. minSdk 26, so no legacy PNGs are needed.
- `play-store-icon-512.png`: Play Console icon. `icon-full-1024.png`: full-size flat version.
- `preview.png`: circle, rounded square, monochrome, and 48 px checks.
- The earlier deadpan version is kept in `docs/brand/app-icon-deadpan-alt/` as an alternative.

**To ship it (design milestone only):** copy `res/` into `app/src/main/res/`, replacing the current launcher icon files,
and make sure `AndroidManifest.xml` uses `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`.
