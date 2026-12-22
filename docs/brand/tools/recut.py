"""Cuts Sunrex out of the official sheets as clean flat art: python3 docs/brand/tools/recut.py (needs numpy, opencv, scipy, Pillow).

Every pixel gets one of the flat colours he is drawn with. The sheets' blotchy outline is repaired, edges are smoothed at
several times the size, and the edge is shrunk against his own outline colour, so no white fringe is left on dark screens.
"""
import os, sys
import cv2
import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
B = ROOT + '/docs/brand/'
A, X, P, Q = (B + f + '.png' for f in ('03-expressions-a-dry-light', '04-expressions-b-dark-absurd', '05-poses-actions', '05b-poses-props-fixed'))
#           colour in the sheets      colour in the app
FLAT = {
    'line':   ((36, 12, 6),           (42, 15, 9)),
    'gold':   ((250, 164, 52),        (250, 166, 53)),
    'spike':  ((238, 106, 34),        (240, 110, 38)),
    'cream':  ((252, 234, 205),       (253, 236, 208)),
    'white':  ((253, 247, 238),       (255, 250, 242)),
    'mouth':  ((104, 28, 24),         (110, 30, 28)),
    'tongue': ((218, 106, 88),        (224, 108, 92)),
    'drop':   ((188, 218, 226),       (176, 220, 232)),
    'phone':  ((62, 52, 52),          (66, 56, 58)),
}
NAMES = list(FLAT)
SRC = np.array([FLAT[n][0] for n in NAMES], np.float32)
OUT = np.array([FLAT[n][1] for n in NAMES], np.float32)
SOLID = {'mouth': 160, 'spike': 60, 'tongue': 60, 'drop': 40, 'phone': 1500, 'white': 30, 'gold': 14, 'cream': 90, 'line': 4}  # smallest believable patch, in sheet pixels
THICK = {'mouth': 7, 'phone': 14}
MARKS = (255, 243, 228)  # shouting lines, "?" and drops around him: cream, or they vanish on maroon


def lab(rgb):
    return cv2.cvtColor((np.asarray(rgb, np.float32) / 255).reshape(-1, 1, 3), cv2.COLOR_RGB2LAB).reshape(-1, 3)


def cut(src, box, out, height, only=None, scale=4, marks=True):
    im = np.asarray(Image.open(src).convert('RGB').crop(box))
    h, w = im.shape[:2]
    W, H = w * scale, h * scale
    big4 = cv2.GaussianBlur(cv2.resize(im, (W, H), interpolation=cv2.INTER_CUBIC), (0, 0), 0.45 * scale)
    a = big4.astype(np.float32)
    lum = a @ np.array([0.299, 0.587, 0.114], np.float32)
    px = scale * scale
    fills = [i for i, n in enumerate(NAMES) if n != 'line' and n in (only or NAMES[:7])]
    d = np.linalg.norm(lab(a).reshape(H, W, 1, 3) - lab(SRC[fills]).reshape(1, 1, -1, 3), axis=3)
    # paint we are sure of: close to a flat colour, calm, and a patch of believable size
    calm = cv2.morphologyEx(lum, cv2.MORPH_GRADIENT, np.ones((scale + 1, scale + 1), np.uint8)) < 34
    near = np.array(fills)[d.argmin(2)]
    white = (a.min(2) > 224) & (a.max(2) - a.min(2) < 24)
    lb, _ = ndimage.label(white)
    edge = set(np.unique(np.concatenate([lb[0], lb[-1], lb[:, 0], lb[:, -1]]))) - {0}
    paper = np.isin(lb, list(edge))
    PAPER = len(NAMES)
    sure = np.where(calm & (d.min(2) < 24) & ~paper, near, -1)
    for i in fills:
        l, n = ndimage.label(sure == i)
        if n:
            size = ndimage.sum(sure == i, l, range(1, n + 1))
            bad = size < SOLID[NAMES[i]] * px
            if NAMES[i] in THICK:  # as dark as a blotch in the outline, but never as thin
                deep = ndimage.maximum(ndimage.distance_transform_edt(sure == i), l, range(1, n + 1))
                bad |= deep < THICK[NAMES[i]] * scale
            sure[np.isin(l, 1 + np.flatnonzero(bad))] = -1
    sure[paper] = PAPER
    idx = ndimage.distance_transform_edt(sure < 0, return_distances=False, return_indices=True)
    paint = sure[tuple(idx)]
    # where two paints meet without a line between them, the pixel's own colour decides
    # the line: darker than halfway between his outline and the paint beside it (blotches in the outline are too)
    level = np.append(SRC @ np.array([0.299, 0.587, 0.114], np.float32), 252)[paint]
    level = cv2.GaussianBlur(level.astype(np.float32), (0, 0), 0.8 * scale)
    line = lum < 18 + (level - 18) * LINE
    st = cv2.GaussianBlur
    masks = np.stack([st((paint == i).astype(np.float32), (0, 0), 0.7 * scale) for i in fills + [PAPER]], 2)
    paint = np.array(fills + [PAPER])[masks.argmax(2)]
    l, n = ndimage.label(line)
    if n:
        size = ndimage.sum(line, l, range(1, n + 1))
        line[np.isin(l, 1 + np.flatnonzero(size < 5 * px))] = False
    cls = np.where(line, 0, paint)
    fg = cls != PAPER
    col = OUT[np.minimum(cls, len(NAMES) - 1)]
    # keep him and the marks near him, not neighbours cut by the cell
    l, n = ndimage.label(fg)
    size = ndimage.sum(fg, l, range(1, n + 1)); big = int(np.argmax(size)) + 1
    keep = np.zeros_like(fg); mark = np.zeros_like(fg)
    for i, s in enumerate(ndimage.find_objects(l), 1):
        cutoff = s[0].start == 0 or s[1].start == 0 or s[1].stop == W or s[0].stop == H
        if i == big: keep |= l == i
        elif size[i - 1] > 26 * scale * scale and not cutoff and marks:
            keep |= l == i; mark |= l == i
    col[mark & (cls == 0)] = MARKS
    body = l == big
    col[~keep] = OUT[0]
    near_mark = ndimage.binary_dilation(mark, iterations=scale * 2) & ~keep
    col[near_mark] = MARKS
    ys, xs = np.nonzero(keep)
    y1 = np.nonzero(body)[0].max() + 1
    # a bust ends in a straight cut: stop just above it, so its edge is clean
    flat = body[y1 - 3 * scale:y1 - 2 * scale].sum(1).mean() > 0.6 * (np.nonzero(body)[1].max() - np.nonzero(body)[1].min())
    if flat: y1 -= int(2.5 * scale)
    y0, x0, x1 = ys.min(), xs.min(), xs.max() + 1
    c, m = col[y0:y1, x0:x1], (keep[y0:y1, x0:x1] * 255).astype(np.uint8)
    ww = round((x1 - x0) * height / (y1 - y0))
    rgb = cv2.resize(np.clip(c, 0, 255).astype(np.uint8), (ww, height), interpolation=cv2.INTER_AREA)
    al = cv2.resize(m, (ww, height), interpolation=cv2.INTER_AREA)
    r = Image.fromarray(np.dstack([rgb, al]), 'RGBA')
    save(r, out)
    return r


def save(r, out):
    a = np.asarray(r).copy()
    a[a[:, :, 3] == 0] = 0
    Image.fromarray(a, 'RGBA').save(out, 'WEBP', quality=QUALITY, alpha_quality=90, method=6)


QUALITY = 88
LINE = 0.47  # how light a pixel may be and still count as line: sets how thick his outline is


def cell(r, c, cols=4, rows=3, W=1254, H=1254):
    cw, ch = W / cols, H / rows
    return int(c * cw) + 1, int(r * ch) + 1, int((c + 1) * cw) - 1, int((r + 1) * ch) - 1


T = 420  # px: 140 dp on a 3x phone
JOBS = {
    'deadpan': (A, cell(0, 0)), 'grin': (A, cell(1, 0)), 'proud': (A, cell(1, 1)), 'sweat': (A, cell(2, 0), T, NAMES[:8]),
    'yawn': (A, cell(2, 1)), 'giggle': (A, cell(2, 2)), 'really': (A, cell(2, 3)),
    'roar': (X, cell(0, 0)), 'panic': (X, cell(1, 0)), 'betrayed': (X, cell(1, 2)), 'glee': (X, cell(2, 3)),
    'sleeping': (P, (1160, 100, 1510, 330), 300), 'mug': (Q, (1010, 180, 1536, 830), T + 60), 'phone_sit': (Q, (480, 250, 1040, 830), T, NAMES),
}
if __name__ == '__main__':
    dest = sys.argv[1] if len(sys.argv) > 1 else ROOT + '/app/src/main/res/drawable-xxhdpi/'
    for k, j in JOBS.items():
        src, box, h, only = (list(j) + [T, None])[:4] if len(j) == 2 else (list(j) + [None])[:4]
        cut(src, box, dest + 'sunrex_%s.webp' % k, h, only)
        print(k, os.path.getsize(dest + 'sunrex_%s.webp' % k))
