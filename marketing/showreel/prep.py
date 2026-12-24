"""Prepare showreel assets that come from the app's own output.

- assets/mat/*.jpg   : the app's real 3D-letter exports (GOLD / CHROME / ICE / HOLO and the
                       Main character look), with the optional "Made with" corner mark painted back
                       to the original photo pixels (the photo under it is unchanged).
- assets/contours.json: subject outlines (from the app's ML Kit cut-outs) used by the through-line,
                       normalised to the photo box (0..1).

Run: python prep.py   (from marketing/showreel)
"""
import json, os
import numpy as np
import cv2
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
TPL = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'assets', 'templates')
SCRATCH = os.environ.get('MAT_SRC', '')  # folder with w_gold.jpg ... (pulled from the emulator)


def clean_mark(export_path, original_path, out_path):
    ex = np.array(Image.open(export_path).convert('RGB')).astype(np.int16)
    og = np.array(Image.open(original_path).convert('RGB').resize((ex.shape[1], ex.shape[0]))).astype(np.int16)
    h, w = ex.shape[:2]
    # The mark sits in the bottom-right corner; text layers are far above it.
    y0, x0 = int(h * 0.90), int(w * 0.55)
    diff = np.abs(ex - og).sum(2)
    region = diff[y0:, x0:] > 40
    ys, xs = np.nonzero(region)
    out = ex.copy()
    if len(xs):
        bx0, bx1 = x0 + xs.min() - 12, x0 + xs.max() + 12
        by0, by1 = y0 + ys.min() - 12, y0 + ys.max() + 12
        out[by0:by1, bx0:bx1] = og[by0:by1, bx0:bx1]
        print(os.path.basename(out_path), 'mark box', (bx0, by0, bx1, by1))
    Image.fromarray(out.clip(0, 255).astype(np.uint8)).save(out_path, quality=95)


def contour(fg_path, n=420, grow=0.010):
    a = np.array(Image.open(fg_path).convert('RGBA'))[:, :, 3]
    h, w = a.shape
    m = (a > 110).astype(np.uint8) * 255
    k = max(3, int(round(w * grow)) | 1)
    m = cv2.dilate(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (k, k)))
    m = cv2.GaussianBlur(m, (0, 0), w * 0.006)
    m = (m > 127).astype(np.uint8) * 255
    cs, _ = cv2.findContours(m, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)
    c = max(cs, key=cv2.contourArea)[:, 0, :].astype(np.float64)
    # Smooth along the curve, then resample evenly by arc length.
    pad = 9
    ext = np.vstack([c[-pad:], c, c[:pad]])
    ker = np.ones(2 * pad + 1) / (2 * pad + 1)
    sm = np.stack([np.convolve(ext[:, i], ker, mode='same')[pad:-pad] for i in range(2)], 1)
    seg = np.r_[0, np.cumsum(np.hypot(*np.diff(np.vstack([sm, sm[:1]]), axis=0).T))]
    total = seg[-1]
    loop = np.vstack([sm, sm[:1]])
    ts = np.linspace(0, total, n, endpoint=False)
    xs = np.interp(ts, seg, loop[:, 0]); ys = np.interp(ts, seg, loop[:, 1])
    # Start the loop at the top-most point (the head), going clockwise on screen.
    top = int(np.argmin(ys))
    xs = np.roll(xs, -top); ys = np.roll(ys, -top)
    if np.cross(np.r_[xs[1] - xs[0], ys[1] - ys[0]], np.r_[xs[5] - xs[0], ys[5] - ys[0]]) < 0:
        pass
    return [[round(x / w, 5), round(y / h, 5)] for x, y in zip(xs, ys)]


def hires(name, out, crop, width=None):
    """A 4:5 copy of one of the owner's photos: cropped to the photo box's aspect (crop = top, bottom in px)
    and scaled to `width` (default: doubled) with Lanczos, plus a light unsharp mask when it grows. Its cut-out
    gets the same crop and scale, so the outline still fits."""
    from PIL import ImageFilter
    ph = os.path.join(HERE, 'assets', 'photos')
    im = Image.open(os.path.join(ph, name + '.jpg')).convert('RGB')
    fg = Image.open(os.path.join(ph, name + '_fg.png')).convert('RGBA')
    w, h = im.size
    box = (0, crop[0], w, h - crop[1])
    k = (width or 2 * w) / w
    size = (round(w * k), round((h - crop[0] - crop[1]) * k))
    big = im.crop(box).resize(size, Image.LANCZOS)
    if k > 1.2: big = big.filter(ImageFilter.UnsharpMask(radius=2.2, percent=70, threshold=2))
    big.save(os.path.join(ph, out + '.jpg'), quality=93)
    fg.crop(box).resize(size, Image.LANCZOS).save(os.path.join(ph, out + '_fg.png'))
    print(out, size)
    return box, size


def toons(src, box, size, mask):
    """The sticker sheet's looks: the app's own Toonify output (StylizeSheet's debug dump of every look,
    pulled from the emulator into `src`), cut to the same 4:5 box as its photo, with the photo's cut-out as
    the alpha, as the sheet shows them."""
    a = Image.open(mask).convert('RGBA').split()[3]
    for k in ['CARTOON', 'COMIC', 'POP', 'PENCIL']:
        im = Image.open(os.path.join(src, k + '.png')).convert('RGBA').crop(box).resize(size, Image.LANCZOS)
        im.putalpha(a)
        im.resize((512, 640), Image.LANCZOS).save(os.path.join(HERE, 'assets', 'toon', k + '.png'))
    print('toons from', src)


def main():
    # u4 (the man in the suit) plays the hook and BOSS MODE at full screen: 487 x 694 is too small for that
    hires('u4', 'u4x', (40, 45))
    # u5 (the young man in glasses) is the sticker sheet's photo; its looks come from the app (TOON_SRC)
    box, size = hires('u5', 'u5c', (10, 46), width=512)
    if os.environ.get('TOON_SRC'):
        toons(os.environ['TOON_SRC'], box, size, os.path.join(HERE, 'assets', 'photos', 'u5c_fg.png'))
    out_mat = os.path.join(HERE, 'assets', 'mat')
    os.makedirs(out_mat, exist_ok=True)
    flip = os.path.join(TPL, 'flip.webp')
    if SCRATCH:
        for name in ['gold', 'chrome', 'ice', 'holo']:
            clean_mark(os.path.join(SCRATCH, 'w_%s.jpg' % name), flip, os.path.join(out_mat, '%s.jpg' % name))
        clean_mark(os.path.join(SCRATCH, 'gold.jpg'), flip, os.path.join(out_mat, 'main_character_gold.jpg'))
    data = {}
    for name in ['boss', 'flip', 'campus', 'soft', 'chill', 'ride', 'lol', 'dnd', 'slow', 'wfh']:
        data[name] = contour(os.path.join(TPL, name + '_fg.webp'))
    for k in ['u1', 'u2', 'u3', 'u4', 'u5', 'u4x', 'u5c']:
        data[k] = contour(os.path.join(HERE, 'assets', 'photos', k + '_fg.png'))
    with open(os.path.join(HERE, 'assets', 'contours.json'), 'w') as f:
        json.dump(data, f, separators=(',', ':'))
    print('contours', {k: len(v) for k, v in data.items()})


if __name__ == '__main__':
    main()
