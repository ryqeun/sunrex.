"""Cut one character out of a sheet cell: white background -> transparent, crop, scale to 360 px tall, webp."""
import sys, numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

def cut(src, box, out, h=360, pad=0.04):
    im = Image.open(src).convert('RGB').crop(box)
    a = np.asarray(im).astype(int)
    # background = light, low-saturation pixels connected to the cell border
    mx, mn = a.max(2), a.min(2)
    light = (mn > 222) & (mx - mn < 30)
    lab, n = ndimage.label(light)
    border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    bg = np.isin(lab, list(border))
    fg = ~bg
    # keep foreground components: the biggest, plus others not touching the cell edge (action lines, "?")
    fl, m = ndimage.label(fg)
    sizes = ndimage.sum(fg, fl, range(1, m + 1))
    big = int(np.argmax(sizes)) + 1
    keep = np.zeros_like(fg)
    objs = ndimage.find_objects(fl)
    for i in range(1, m + 1):
        sl = objs[i - 1]
        touches = sl[0].start == 0 or sl[1].start == 0 or sl[0].stop == fg.shape[0] or sl[1].stop == fg.shape[1]
        if i == big or (sizes[i - 1] > 40 and not touches):
            keep |= fl == i
    alpha = Image.fromarray((keep * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(0.7))
    rgba = im.convert('RGBA'); rgba.putalpha(alpha)
    ys, xs = np.nonzero(keep)
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
    p = int((y1 - y0) * pad)
    rgba = rgba.crop((max(0, x0 - p), max(0, y0 - p), min(im.width, x1 + p), min(im.height, y1 + p)))
    w = round(rgba.width * h / rgba.height)
    rgba = rgba.resize((w, h), Image.LANCZOS)
    save(rgba, out)
    return rgba


def save(rgba, out):
    """64 colours, lossless: about 10 KB each, so the art fits the APK size budget (docs/BUDGETS.md)."""
    rgba.quantize(64, method=Image.FASTOCTREE).convert('RGBA').save(out, 'WEBP', lossless=True, method=6)

if __name__ == '__main__':
    src, x0, y0, x1, y1, out = sys.argv[1:7]
    cut(src, (int(x0), int(y0), int(x1), int(y1)), out)
