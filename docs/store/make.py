#!/usr/bin/env python3
"""A9: writes the Google Play graphics in this folder at Play's exact sizes.

  ./gradlew testDebugUnitTest --tests '*ScreenshotsTest.store' -Pshots   # the six raw screens
  python3 docs/store/make.py [caption-font.ttf]                          # needs Pillow; made with Archivo Black (OFL)
"""
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs/store"
GOLD, DEEP = (255, 162, 39), (115, 19, 36)  # Action and the icon's maroon (docs/BRAND.md, "Colours")
SHOTS = [
    ("ring", "No Stop button.\nYou get maths."),
    ("ring-wrong", "Wrong? Nice try.\nHave a fresh one."),
    ("home", "Loud alarms.\nZero ads."),
    ("editor", "You pick the time.\nI pick the fight."),
    ("still-up", "Back in bed?\nI do check."),
    ("guide", "Teach your phone\nnot to mute me."),
]


def font():
    path = sys.argv[1] if len(sys.argv) > 1 else subprocess.check_output(["fc-match", "-f", "%{file}", "Archivo Black"], text=True)
    return ImageFont.truetype(path, 92)


def shot(n, name, caption, face):
    raw = Image.open(ROOT / f"app/build/shots/{name}-store.jpg").convert("RGB")
    assert raw.size == (1080, 2400), raw.size
    page = Image.new("RGB", (1080, 2400), GOLD)
    ImageDraw.Draw(page).multiline_text((540, 215), caption, DEEP, face, anchor="mm", align="center", spacing=18)
    w, h = 864, 1920
    frame = Image.new("L", (w, h), 0)
    ImageDraw.Draw(frame).rounded_rectangle((0, 0, w - 1, h - 1), 56, fill=255)
    ImageDraw.Draw(page).rounded_rectangle((108 - 14, 410 - 14, 108 + w + 13, 410 + h + 13), 68, fill=DEEP)
    page.paste(raw.resize((w, h), Image.LANCZOS), (108, 410), frame)
    page.save(OUT / f"phone-{n}-{name}.png")


face = font()
for n, (name, caption) in enumerate(SHOTS, 1):
    shot(n, name, caption, face)
# Whole wordmark, tagline and line-up, nothing scaled (STORE_LISTING.md: crop of the X header, text away from the edges).
Image.open(ROOT / "docs/brand/12-header-x-1500x500.png").convert("RGB").crop((227, 0, 1251, 500)).save(OUT / "feature-graphic-1024x500.png")
Image.open(ROOT / "docs/brand/app-icon/play-store-icon-512.png").convert("RGBA").save(OUT / "icon-512.png")
