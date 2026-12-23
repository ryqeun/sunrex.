# Sunrex brand and mascot bible

Sunrex is the mascot and the app. He is a meme character first: deadpan, judgmental, sometimes unhinged,
never mean. He has to work for every age and every kind of humour (dry, wholesome, absurd, dark),
in memes, ads and short animations.

## Official reference images (docs/brand/)

| File | What it is | Status |
|---|---|---|
| `02b-model-sheet-spikes-fixed.png` | Model sheet with the back view fixed (one row of spikes), from the owner on Dec 18 | **Master reference.** Attach to every new image prompt. |
| `02-model-sheet.png` | Model sheet before the back-spike fix | Archive |
| `03-expressions-a-dry-light.png` | 12 faces: deadpan, side-eye, smug, fake innocent, happy, proud (arms on hips), confused (with ?), slow blink, embarrassed, yawn, giggle, "really?" | Official (Dec 2 fix) |
| `03-old-expressions-a.png` | Before the proud/confused fix | Archive |
| `04-expressions-b-dark-absurd.png` | 12 faces: unhinged roar, maniacal laugh, scheming, thousand-yard stare, panic, sobbing, betrayed, villain smirk, twitch smile, soul leaving body, menacing stare from dark, gremlin glee | Official |
| `05-poses-actions.png` | 12 full-body poses for animation | Official, but use `05b` for the 3 prop poses |
| `05b-poses-props-fixed.png` | Phone, sitting with phone, mug: arms kept tiny | Official (Dec 2 fix) |
| `06-style-modes.png` | The 5 style modes side by side | Official |
| `07-pfp.png` | Profile picture: deadpan stare, raised brow, maroon background, gold glow | Official |
| `08-banner.png` | First banner, about 2.5:1 | Archive |
| `11-banner-youtube-2560x1440.png` | **Final YouTube banner**, everything inside the 1546x423 safe band | Official |
| `12-header-x-1500x500.png` | **Final X/Twitter header** | Official |
| `10-banner-chatgpt-safe-area.png` | ChatGPT's Fix 4c output (wordmark top was ~18 px outside the band; Claude shrank it 10% to make 11) | Archive |
| `09-banner-16x9-draft.png` | 16:9 banner, all 5 modes incl. Gross-up | Draft: good for the X crop; for YouTube the content must shrink into the centre band (Known fixes) |
| `13-proud-half.png`, `14-detective-half.png` | Half body for standing on a card (owner, Dec 23). Cut with `python3 docs/brand/make_mood.py PICTURE NAME` | Official |
| `01-sheet-v2-original.png` | First meme-style sheet that set the look | Archive |
| `00-retired-cute-v0.png` | First cute version | **Retired.** Too cute. Do not use. |

All images were made in ChatGPT (raster, about 1254 px). They are not vector.

## Character rules

- Chunky, pear-shaped cartoon T-rex, about 3 heads tall.
- Gold-orange skin `#F5A623`, cream belly `#FFF4E6`, darker orange spikes.
- ONE single row of triangle spikes from head to tail tip.
- Big heavy jaw, small white triangle teeth.
- Default face: heavy half-closed lids, small black pupils, flat unimpressed mouth.
- Extremely tiny, useless arms with 3 little claws. The arms are the running gag: they cannot reach things.
  Props (phone, mug) are held close against the chest; the arms never get longer.
- Thick legs, short tail.
- Rough, slightly wobbly dark-brown marker outline `#3A1A12`.
- Flat colours, at most one soft shadow tone. Never cute, chibi or sparkly-eyed.
- Brand background: maroon `#731324`, taken from the owner's app icon (Dec 23, 2026).
- Must not resemble RUCKUS's grumpy alarm clock, the Chrome dino, Toy Story's Rex, Snorlax,
  or memes like Pepe, Wojak, Doge, Trollface or "This is fine".

## Five style modes (one character, every humour)

| Mode | Humour | Look |
|---|---|---|
| BASE | everyday, dry | flat, deadpan |
| GROSS-UP | dramatic, absurd | sudden over-detailed close-up: scales, bloodshot eyes, sweat |
| DOODLE | low-effort internet humour | crude MS-Paint scribble |
| NOIR | dark humour | night, red alarm-clock glow from below, long shadows |
| SOFT | wholesome | warm golden light, gentle smile, holding a tiny sun |

Dark humour stays about mornings, sleep and alarm suffering. No gore, no real tragedies, never mean.

## STYLE LOCK (paste at the top of every image prompt, and attach 02-model-sheet.png)

```
STYLE LOCK — Sunrex: a chunky, pear-shaped cartoon T-rex. Gold-orange skin #F5A623, cream belly #FFF4E6, one single row of darker orange triangle spikes from head to tail tip. Big heavy jaw with small white triangle teeth. Default face: heavy half-closed eyelids, small black pupils, flat unimpressed mouth. Extremely tiny, useless arms with 3 little claws; props are held close to the chest and the arms never get longer. Thick legs, short tail. Rough, slightly wobbly dark-brown marker outline #3A1A12. Flat colors with at most one soft shadow tone. Match the attached reference sheet exactly; never make him cute, chibi or sparkly-eyed.
```

## Prompts used (ChatGPT image generation)

### Model sheet
```
[STYLE LOCK]
Make a clean animation model sheet of Sunrex on white: front, 3/4, side and back views (back shows ONE row of spikes, same as the side view), with a height chart showing he's about 3 heads tall, and close-ups of his eye shape, teeth, arm and foot. No text except small view labels.
```

### Expressions A: dry and light
```
[STYLE LOCK]
Expression sheet, 12 head-and-shoulders faces in a 4x3 grid on white, each clearly different at a glance: deadpan stare, judging side-eye (one brow up), smug, fake innocent smile, genuine happy grin, proud chest-out, confused, unimpressed slow blink, embarrassed sweat, sleepy yawn, quiet giggle, "really?" squint. No text.
```

### Expressions B: dark, absurd, chaos
```
[STYLE LOCK]
Expression sheet, 12 faces in a 4x3 grid on white: unhinged roar (tiny pin-dot pupils, jaw extremely wide, sound lines), maniacal laugh, evil scheming grin with steepled tiny claws, thousand-yard stare (dead-inside, empty eyes, dark circles), screaming panic, dramatic sobbing waterfall tears, betrayed gasp, villain smirk in shadow, twitching eye with forced smile, soul leaving body (faint ghost Sunrex floating up), menacing slow stare from the dark, chaotic gremlin glee. Funny, never gory. No text.
```

### Poses and actions
```
[STYLE LOCK]
Full-body action sheet, 12 poses on white: walking, running with tiny arms flailing, sneaking on tiptoe, sleeping curled up, falling flat on his face, failing to reach a high object (arms way too short), typing on a phone with tiny claws, dancing badly, sitting cross-legged scrolling, jumping on a bed, holding a coffee mug with both tiny arms, dramatic slow walk away from an explosion. Same proportions in every pose. No text.
```

### Style modes
```
[STYLE LOCK]
Show the same Sunrex in 5 panels side by side, labeled small underneath:
BASE (normal flat style, deadpan),
GROSS-UP (sudden over-detailed dramatic close-up of his face: textured scales, veiny bloodshot eyes, sweat drops, gritted teeth, still funny),
DOODLE (crude low-effort MS-Paint scribble version, wobbly lines, uneven fill),
NOIR (dark humour mood: night bedroom, harsh red alarm-clock glow from below, long shadows, unsettling grin),
SOFT (wholesome: warm golden morning light, gentle smile, holding a tiny sun).
Each panel must clearly be the same character.
```

### Profile picture
```
[STYLE LOCK]
Square profile picture: Sunrex head and shoulders, centered, with his signature deadpan half-lidded stare looking straight at the viewer, one brow very slightly raised, like he knows you snoozed. Solid deep maroon background #731324 with a subtle gold sunrise glow behind his head. Bold and readable at tiny sizes, safe for a circle crop. No text.
```

### Banner
```
[STYLE LOCK]
Wide banner 2560x1440: a lineup of Sunrex in his style modes walking left to right like a band poster: Soft Sunrex, Base deadpan Sunrex, Doodle Sunrex, Noir Sunrex lit red, and in the middle a big Base Sunrex doing his unhinged roar. Background: deep maroon #731324 night turning into a gold dawn. Left of center: "SUNREX" in a bold chunky rounded cream (#FFF4E6) wordmark, and below it, smaller: "The Alarm That Fights Back." Keep all characters and text inside the centre 1546x423 area. Spell the text exactly. No other text.
```

### Meme template
```
[STYLE LOCK]
Using the attached Sunrex sheets exactly, make a meme image: [SCENE]. Sunrex's expression: [EXPRESSION from the sheets]. Style mode: [BASE / GROSS-UP / DOODLE / NOIR / SOFT]. Bold and readable on a phone. Leave space at the top and bottom for meme text. No text in the image.
```
Add the captions yourself (Canva or a meme app): it's faster, the spelling is always right, and one image can test many jokes.

## Ad meme ideas

- Unhinged roar into a sleeping person's ear: "OTHER ALARMS: gentle chimes / SUNREX:"
- Judging side-eye at a finger reaching for snooze: "YOU: just 5 more minutes / SUNREX: we both know that's a lie"
- Tiny arms failing to reach a ringing phone on a shelf: "ME TRYING TO SNOOZE SUNREX / NOT HAPPENING"
- Smug next to a math problem: "Solve it or stay awake. Your choice."
- Side-eye 3 minutes after dismissing: "Still up? Sunrex will check."
- Proud: "No ads. No subscription. Just violence (gentle)."

## Known fixes (Dec 2, 2026)

1. **Back view spikes** (model sheet): drawn as a chain of diamonds down the middle of the back. They should be one row of
   triangles along the spine, matching the side view. Low priority: the back is rarely seen in memes, but fix it before animating turnarounds.
2. **Arms grow when holding props** (poses: phone, mug): the arms stretch longer than on the model sheet. Rule added to STYLE LOCK.
3. **Expressions A**: "proud chest-out" has an oddly twisted arm. "Confused" and the big round-eye faces use a different eye
   style; fine for surprise, but don't use round eyes as the default.
4. **Banner size**: the image is about 2.5:1, not 16:9. For YouTube (2560x1440, safe area 1546x423), extend the sky up and
   down, and keep only the roar, the wordmark and the 2 nearest dinos inside the safe area; the outer dinos get cropped on phones.
   For X (1500x500) it needs only a light crop. The lineup also has two Base dinos (2nd and last); swap the last for Gross-up.
5. **App icon**: done (Dec 23, 2026), see "App icon" below.
6. **Raster only**: for print or very large use, redraw or vectorise the final approved poses.

## Fix prompts (Dec 2, 2026)

Attach `02-model-sheet.png` plus the image being fixed, and put the STYLE LOCK on top.

### Fix 1: back view spikes (attach the model sheet)
```
[STYLE LOCK]
Redraw ONLY the back view of this model sheet; keep everything else identical. Seen from behind, the spikes are ONE single row of darker orange triangles running down the centre of the spine from the top of the head to the tail tip, pointing up and back, getting smaller toward the tail, exactly matching the spikes in the side view. No diamonds, no chain shape. Same pose, size, outline and colors.
```

### Fix 2: arms with props (attach the poses sheet)
```
[STYLE LOCK]
Redraw only the 3 prop poses on this sheet (typing on a phone, sitting scrolling, holding a coffee mug). His arms must stay exactly as tiny as on the model sheet: the phone and mug are pressed tight against his chest and belly, held with just the little claws, his head bent down close to the phone. The arms never stretch. Keep every other pose identical.
```

### Fix 3: Expressions A (attach the Expressions A sheet)
```
[STYLE LOCK]
Keep this sheet identical except: fix "proud chest-out" (row 2, second) so he faces front, chest puffed, chin up, smug closed-eye smile, both tiny arms resting on his hips, no twisted limbs. Change "confused" (row 2, third) to use his normal heavy-lidded eyes with one brow up, the other down, and a small question-mark squiggle above his head.
```

### Fix 4a: YouTube banner (attach the banner)
```
Extend this exact banner into a 16:9 image (2560x1440) by adding more maroon night sky with faint stars above and darker ground below. Do not change, move or resize the characters or the text. Keep the "SUNREX" wordmark, the tagline and the big roaring Sunrex inside the centre 1546x423 area. Replace the last dinosaur on the right with a GROSS-UP Sunrex (over-detailed face, bloodshot eyes, sweat drops), same size and walk pose, so all 5 style modes appear once.
```

### Fix 4b: X/Twitter header (attach the fixed banner)
```
Crop this banner to exactly 1500x500, keeping the SUNREX wordmark, tagline and the roaring Sunrex fully visible and centred. Don't change anything else.
```

### Optional: app icon draft (attach 07-pfp.png; final icon belongs to the design milestone)
```
[STYLE LOCK]
Make an Android app icon, 1024x1024: only Sunrex's head and the top of his tiny arms, front-facing, deadpan half-lidded stare with one brow raised, filling the centre 60% of the square. Flat solid maroon #731324 background with a soft gold sunrise glow behind the head. Extra-thick outline, very simple shapes, no small details, readable at 48 px. No text, no rounded-corner frame.
```

## Fix status (Dec 2, 2026, after the first round)

- Fix 2 arms: DONE (`05b-poses-props-fixed.png`).
- Fix 3 Expressions A: DONE (`03-expressions-a-dry-light.png` replaced).
- Fix 4a banner: half done. 16:9 with all 5 modes, but the wordmark top and the dinos' lower halves fall outside
  YouTube's centre band (1546x423 of 2560x1440), so they get cut on desktop and phones. Needs Fix 4c.
- Fix 4b X header: OK to crop from `09-banner-16x9-draft.png` now (everything fits a 3:1 strip).
- Fix 1 back spikes: DONE Dec 18 (`02b-model-sheet-spikes-fixed.png`, from the owner).
- App icon vs pfp: same face and style, but a separate file. The icon is just the head, bigger and simpler, inside
  Android's centre safe zone, with no body or arms near the edges. Make it in the design milestone.

### Fix 4c: YouTube safe area (attach `09-banner-16x9-draft.png`)
```
Keep this exact banner art, colors and text, but scale the whole group (the SUNREX wordmark, the tagline and all six dinosaurs) down together so all of it fits inside a horizontal strip across the middle of the image: from 35% to 65% of the image height, and within the centre 60% of the width. Fill everything outside that strip with more of the same maroon night sky, stars, clouds and dark ground. Output 2560x1440. Spell the text exactly as it is now.
```

- Dec 2, later: Fix 4a/4b/4c DONE. Final files: `11-banner-youtube-2560x1440.png` and `12-header-x-1500x500.png`.

- Dec 2, later: APP ICON DONE (art only). See `docs/brand/app-icon/README.md`. It ships in the design milestone, not before.
- Dec 2, later: icon switched to the ROAR (docs/brand/app-icon/); pfp stays deadpan. Deadpan icon kept in app-icon-deadpan-alt/.

## Art in the app (D6, Dec 18, 2026)

`docs/brand/tools/recut.py` cuts 14 moods from the official sheets into `app/src/main/res/drawable-xxhdpi/sunrex_*.webp`
(flat colours, line traced at 4x so no white fringe is left, 420 px, about 19 KB each).
Re-run it after a sheet changes; never draw a new pose by hand. Where each mood shows (`ui/Mood.kt`):

| Mood | Sheet | Where |
|---|---|---|
| deadpan | Expressions A | Home, no alarms yet |
| grin / yawn | Expressions A | Home, next ring (yawn at night) |
| glee / proud | Expressions B / A | Home, after a morning won (proud from 3 in a row) |
| sleeping | Poses | Home, every alarm off |
| sweat / panic | Expressions A / B | Home, setup warnings / force-closed |
| giggle | Expressions A | Poke Sunrex on the home card |
| roar | Expressions B | Ring screen |
| mug | Poses (05b) | Wake check |
| phone sit | Poses (05b) | First run |
| betrayed | Expressions B | Missed-alarm notice |
| really | Expressions A | Ring screen, wrong answer |

## The look of the app (Dec 23, 2026)

Sunrex is the only loud thing on the screen. Everything around him is flat and quiet:

- **Every colour has one job** (table below). `ThemeContrastTest` checks that every pair can be read, in light and dark.
- **Clean shapes:** 24 dp corners, pill buttons, no outlines, no shadows, never a box inside a box. (The hand-cut "marker" cards
  of Dec 22 looked cheap on a phone and are gone.)
- **He stands on things:** on the first card, on the ring panel. He never floats in a corner.
- **He is the sunrise** (`Modifier.sunburst` in `ui/Look.kt`): the glow and rays of the app icon behind him, soft on home and "Still up?",
  full strength on the ring screen.
- **One line first, depth behind a tap** (`Fold`): each fold shows its current choice, and opens by itself only when something is wrong.
- **Loud type:** Archivo Black (OFL) for times, sums, keys and headings. Sentences stay in the phone's own font.
- Headings are sentence case. No all-caps labels.
- **Motion answers you:** a wrong answer shakes, a right one pops, a new mood makes him jump. Only his breathing moves by itself, and
  "Remove animations" stops all of it.

### Colours (light and dark, Dec 23, 2026)

**Orange: press it, or it is on. Green: it passed. Coral or red: fix it.** Never use one for another's job, and never colour alone:
a state always has its own icon and word too. The names and values live in `ui/Theme.kt` (`Palette`).

| Role | For | Dark | Light |
|---|---|---|---|
| `Wall` | behind everything (also `res/values*/colors.xml`) | `#1D080F` | `#FFF1DC` |
| `Card` | what lies on the wall | `#38131F` | `#FFFCF7` |
| `Key` | what you press on a card, thin dividers | `#53202E` | `#FFE3BD` |
| `Well` | sunk in: answer box, empty dots | `#14050A` | `#F6E0C5` |
| `Quiet` | an alarm that is off | `#290D17` | `#F9E8D0` |
| `Ink` | text | `#FFF1DF` | `#3A0A16` |
| `Soft` | quiet text | `#D9BAB4` | `#74474A` |
| `Action` | buttons, switched-on things | `#FFA227` | `#FFA227` |
| `OnAction` | text on orange | `#2B0B04` | `#2B0B04` |
| `Accent` | orange as text or a link | `#FFA227` | `#9C3B00` (bright orange can't be read on cream) |
| `Good` | a check that passed | `#63D6A0` | `#0A6640` |
| `Warn` | something to fix | `#FF9384` | `#B3141E` |

- The app starts out like the phone; Settings has Like phone, Light and Dark.
- **The ring screen and "Still up?" are always dark.** The ring screen is the icon come alive: maroon `#731324` with the full burst
  (`#FFD14F` into `#FB8D22`) behind the roar.

### App icon (Dec 23, 2026)

The owner's picture: the roar in front of a fire-orange burst on maroon. Source: `docs/brand/app-icon/source-roar-2026-12-23.png`.
`python3 docs/brand/make_icon.py` cuts it into every file (launcher layers, one-colour themed icon, Play Store icon, preview). Never edit
those by hand: replace the source and run it again. `app-icon-deadpan-alt/` is an unused earlier idea.
