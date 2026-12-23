#!/usr/bin/env python3
"""A mood for the app from a picture on white: python3 docs/brand/make_mood.py PICTURE NAME [HEIGHT]

Cuts the white away, trims to Sunrex (a half body keeps its flat bottom) and writes drawable-xxhdpi/sunrex_NAME.webp.
Needs Pillow, numpy and opencv.
"""
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parent.parent.parent / "app/src/main/res/drawable-xxhdpi"
HEIGHT = 420  # like the other moods; give 300 for one only shown small on a page (up to 96 dp)


def cut(path, height):
    rgb = np.asarray(Image.open(path).convert("RGB"))
    white = np.pad((rgb.min(axis=2) > 238).astype(np.uint8), 1, constant_values=1)
    _, lab = cv2.connectedComponents(white, connectivity=4)
    outside = (lab == lab[0, 0])[1:-1, 1:-1]  # white inside him (eyes, teeth) stays
    body = cv2.erode((~outside).astype(np.uint8), np.ones((3, 3), np.uint8))  # drops the pale rim
    ys, xs = np.where(body)
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
    img = Image.fromarray(np.dstack([rgb, body * 255])[y0:y1, x0:x1])
    img = Image.merge("RGBa", img.convert("RGBa").split()).resize((round((x1 - x0) * height / (y1 - y0)), height), Image.LANCZOS)
    return img.convert("RGBA")


if __name__ == "__main__":
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    out = RES / f"sunrex_{sys.argv[2]}.webp"
    cut(sys.argv[1], int(sys.argv[3]) if len(sys.argv) > 3 else HEIGHT).save(out, quality=78, method=6, alpha_quality=80)
    print(out.name, Image.open(out).size, out.stat().st_size, "bytes")
