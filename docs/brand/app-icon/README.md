# Sunrex app icon (ready, not yet in the app)

Made Dec 2, 2026 from `docs/brand/07-pfp.png`: Sunrex was cut out of the pfp, scaled so his face sits inside
Android's adaptive-icon safe zone (centre 66 of 108 dp), and placed on a generated maroon `#6B1E2E` + gold `#F5A623` glow.

- `res/`: drop-in Android resources. Adaptive icon with background, foreground and monochrome (Android 13+ themed icons)
  layers for every density, plus `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`. minSdk is 26, so no
  legacy PNG icons are needed.
- `play-store-icon-512.png`: Play Console icon (Google rounds the corners itself).
- `icon-full-1024.png`: full-size flat version for anything else.
- `preview.png`: circle mask, rounded-square mask, monochrome, and 48 px checks.
- `chatgpt-silhouette-unused.png`: ChatGPT's one-color version; not used, because it was framed differently from the colour icon.

**To ship it (design milestone only):** copy `res/` into `app/src/main/res/`, replacing the current launcher icon files,
and make sure `AndroidManifest.xml` uses `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`.
