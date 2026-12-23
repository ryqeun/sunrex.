#!/usr/bin/env python3
"""Every icon file from one picture (docs/brand/app-icon/source-roar-2026-12-23.png).

    python3 docs/brand/make_icon.py        # app launcher icons, Play Store icon, preview

Needs Pillow, numpy and opencv. A new icon: replace SRC, run, look at preview.png.
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
SRC = HERE / "app-icon/source-roar-2026-12-23.png"
RES = ROOT / "app/src/main/res"
FULL = 1728  # working size of the 108 dp canvas: 16 px per dp
ART = 70 * 16  # the picture covers 70 dp: Android always shows the middle 66 to 72 dp
# Two sizes: Android scales them down cleanly for smaller screens, and five sizes cost 26 KB of APK.
DENSITY = {"xxhdpi": 324, "xxxhdpi": 432}


def layers():
    """The picture cut into Sunrex (with alpha) and the glow behind him."""
    rgb = np.asarray(Image.open(SRC).convert("RGB")).astype(np.int16)
    h, w, _ = rgb.shape
    # The outline is near-black brown; the darkest wall is a clear red.
    ink = (rgb.max(axis=2) < 84).astype(np.uint8)
    # The wall is everything reachable from the edges without crossing ink. The bottom edge isn't a start: he runs off it.
    free = (1 - cv2.dilate(ink, np.ones((3, 3), np.uint8))).astype(np.uint8)
    free[-6:, :] = 0
    _, lab = cv2.connectedComponents(free, connectivity=4)
    wall_ids = {lab[5, 5], lab[5, w - 6], lab[h // 2, 3], lab[h // 2, w - 4], lab[h - 12, 6], lab[h - 12, w - 7]} - {0}
    wall = np.isin(lab, list(wall_ids))
    wall = cv2.dilate(wall.astype(np.uint8), np.ones((5, 5), np.uint8)) & (1 - ink)  # back up to the ink
    wall[-6:, :] = wall[-7, :]
    dino = 1 - wall
    alpha = cv2.GaussianBlur((dino * 255).astype(np.uint8), (0, 0), 0.9)
    # Behind him the glow is carried on from what is around him.
    hole = cv2.dilate(dino, np.ones((13, 13), np.uint8))
    small = 4
    bgr = rgb.astype(np.uint8)[:, :, ::-1]
    lo = cv2.resize(bgr, (w // small, h // small), interpolation=cv2.INTER_AREA)
    lo_hole = cv2.resize(hole, (w // small, h // small), interpolation=cv2.INTER_NEAREST)
    fill = cv2.resize(cv2.inpaint(lo, lo_hole, 9, cv2.INPAINT_TELEA), (w, h), interpolation=cv2.INTER_CUBIC)
    fill = cv2.GaussianBlur(fill, (0, 0), 6)
    soft = cv2.GaussianBlur(hole.astype(np.float32), (0, 0), 3)[..., None]
    glow = (fill * soft + bgr * (1 - soft)).astype(np.uint8)[:, :, ::-1]
    return Image.fromarray(np.dstack([rgb.astype(np.uint8), alpha])), Image.fromarray(glow)


def canvas(img):
    """[img] in the middle of the 108 dp canvas, its edge pixels carried outwards."""
    a = np.asarray(img.resize((ART, ART), Image.LANCZOS))
    pad = (FULL - ART) // 2
    if a.shape[2] == 3:
        return Image.fromarray(cv2.copyMakeBorder(a, pad, pad, pad, pad, cv2.BORDER_REPLICATE))
    out = np.zeros((FULL, FULL, 4), np.uint8)
    out[pad:pad + ART, pad:pad + ART] = a
    out[pad + ART:, pad:pad + ART] = a[-4]  # his body runs on below the picture
    return Image.fromarray(out)


def one_colour(fg):
    """Themed icons (Android 13): his light parts are solid, his outline is the gap between them."""
    a = np.asarray(fg).astype(np.float32)
    light = a[..., :3].max(axis=2)
    solid = np.clip((light - 125) / 40, 0, 1) * (a[..., 3] / 255)  # ink and the dark mouth stay open
    # The sound lines are ink outside his body: keep them, or he looks like he yawns.
    ink = ((light < 84) & (a[..., 3] > 128)).astype(np.uint8)
    n, lab, stats, _ = cv2.connectedComponentsWithStats(ink)
    for i in range(1, n):
        x, y, bw, bh, area = stats[i]
        ring = lab[max(0, y - 14):y + bh + 14, max(0, x - 14):x + bw + 14]
        around = a[max(0, y - 14):y + bh + 14, max(0, x - 14):x + bw + 14, 3]
        if area > 2500 and around[ring == 0].mean() < 60:
            solid[lab == i] = 1
    out = np.zeros(a.shape, np.uint8)
    out[..., :3] = 255
    out[..., 3] = (solid * 255).astype(np.uint8)
    return Image.fromarray(out)


def main():
    fg, bg = map(canvas, layers())
    mono = one_colour(fg)
    for d, px in DENSITY.items():
        for name, img, q in (("background", bg, 80), ("foreground", fg, 82), ("monochrome", mono, 60)):
            img.resize((px, px), Image.LANCZOS).save(RES / f"mipmap-{d}/ic_launcher_{name}.webp", quality=q, method=6, alpha_quality=80)
    src = Image.open(SRC).convert("RGB")
    src.resize((1024, 1024), Image.LANCZOS).save(HERE / "app-icon/icon-full-1024.png")
    store = src.resize((512, 512), Image.LANCZOS)
    for p in (HERE / "app-icon/play-store-icon-512.png", ROOT / "docs/store/icon-512.png"):
        store.save(p)

    # What launchers show: the middle 72 dp under a circle, a rounded square, and the themed version.
    both = Image.alpha_composite(bg.convert("RGBA"), fg)
    tint = Image.composite(Image.new("RGBA", mono.size, "#5A1020"), Image.new("RGBA", mono.size, "#FFDCC2"), mono.getchannel("A"))
    cut = (18 * 16, 18 * 16, 90 * 16, 90 * 16)
    sheet = Image.new("RGB", (1100, 300), "#EFEFEF")
    x = 16
    for img, radius in ((both, 128), (both, 64), (tint, 128)):
        for size, y in ((256, 22),):
            icon = img.crop(cut).resize((size, size), Image.LANCZOS)
            m = Image.new("L", (size * 4, size * 4), 0)
            ImageDraw.Draw(m).rounded_rectangle((0, 0, size * 4 - 1, size * 4 - 1), radius * 4, fill=255)
            sheet.paste(icon, (x, y), m.resize((size, size), Image.LANCZOS))
            tiny = icon.resize((48, 48), Image.LANCZOS)
            sheet.paste(tiny, (830 + (x // 270) * 80, 120), m.resize((48, 48), Image.LANCZOS))
        x += 270
    sheet.save(HERE / "app-icon/preview.png")


if __name__ == "__main__":
    main()
