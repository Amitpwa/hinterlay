"""Builds the photos of the showcase's "Not just people." phone (assets/extra/, git-ignored: pictures the owner supplied
whose licences are unknown, so they are not republished in this public repo).

  python prep_extra.py <folder>

The folder holds, for each name below, <name>.jpg (the photo as supplied) and, where the app found a subject,
cut_<name>.png: the app's own cut-out of that photo (photo editor > Picture > Cut-out sticker on the emulator, the PNG
it saves in files/pictures, trimmed to the subject). For the two forest photos the app found no subject (its cut-out
is the whole picture, and the editor says "No subject was detected in this photo"), so they get no cut-out and the
film lays their words on the ground instead.

Writes assets/extra/<name>.jpg and <name>_fg.png, both 4:5 like the editor's photo window: a crop of the photo, or for
the 2027 phones (a wide picture on flat blue) the flat blue carried on upwards. The _fg.png is the photo's own pixels
under the app's alpha, put back where the trimmed cut-out came from (masked template match, exact on every pixel).

The 2027 phones picture arrives finished: a printed "2027" already sits behind the phones. The film makes that word with
the app instead (it rises behind the phones), so the printed one is painted out of the background first; otherwise both
show, one over the other. The background there is smooth, so a fitted colour surface fills it.
"""
import os
import sys

import cv2
import numpy as np
from PIL import Image

# name: (top of the crop in source pixels, or 'extend' to carry a flat background on upwards; has an app cut-out)
PHOTOS = {
    'x2027': ('extend', True),   # 755 x 518, five phones on flat blue
    'xburger': (20, True),       # 800 x 1067
    'xbiryani': (80, True),      # 638 x 1017, a tray at the right edge, seen from above
    'xpalak': (0, True),         # 500 x 750, a plate from above; the words go across the top, behind the garnish
    'xriver': (110, False),      # 494 x 740, no subject found
    'xpath': (116, False),       # 493 x 740, no subject found
}

# photos whose own printed words sit behind the subject: painted out, so the film's word is the only one
CLEAN = {'x2027'}


def paint_out_words(bg, alpha):
    """Paints a photo's printed words out of a smooth background. bg: H x W x 3 uint8, alpha: the app's cut-out (0-1).
    Each pixel's place on the colour line from background to words (t) finds the words with their soft edges; those
    pixels, and a 3 px ring for JPEG ringing, get a quadratic colour surface fitted to the background around them."""
    img = bg.astype(np.float32)
    H, W, _ = img.shape
    free = alpha < 0.01
    med = np.median(img[free], axis=0)
    c0 = np.median(img[free & (np.linalg.norm(img - med, axis=2) < 40)], axis=0)  # the background
    c1 = np.median(img[free & (np.linalg.norm(img - c0, axis=2) > 80)], axis=0)   # the words
    d = c1 - c0
    t = np.clip(((img - c0) @ d) / (d @ d), 0, 1)
    n, lab, stats, _ = cv2.connectedComponentsWithStats(((t > 0.5) & free).astype(np.uint8), connectivity=8)
    words = np.isin(lab, [i for i in range(1, n) if stats[i, cv2.CC_STAT_AREA] > 2000])  # letters, not specks or rims
    near = cv2.dilate(words.astype(np.uint8), np.ones((9, 9), np.uint8)).astype(bool)
    fill = cv2.dilate(((t > 0.04) & near).astype(np.uint8), np.ones((7, 7), np.uint8)).astype(bool)
    ys, xs = np.nonzero(words)
    x0, x1, y0, y1 = max(0, xs.min() - 48), min(W, xs.max() + 49), max(0, ys.min() - 48), min(H, ys.max() + 49)
    yy, xx = np.mgrid[0:H, 0:W]
    keep = cv2.dilate((fill | (alpha > 0.001)).astype(np.uint8), np.ones((7, 7), np.uint8)) == 0
    train = keep & (yy >= y0) & (yy < y1) & (xx >= x0) & (xx < x1)
    def basis(x, y):
        x, y = x / W, y / H
        return np.stack([np.ones_like(x), x, y, x * x, x * y, y * y], 1)
    out = img.copy()
    for ch in range(3):
        coef, *_ = np.linalg.lstsq(basis(xx[train], yy[train]), img[..., ch][train], rcond=None)
        out[..., ch][fill] = basis(xx[fill], yy[fill]) @ coef
    left = np.clip(((out - c0) @ d) / (d @ d), 0, 1)[fill & (alpha < 0.01)]
    assert left.max() < 0.08, ('words still show', left.max())
    print(f'  painted out the printed words: background {c0.round()}, words {c1.round()}, '
          f'box x {xs.min()}-{xs.max()} y {ys.min()}-{ys.max()}, {fill.sum()} px filled')
    return np.clip(out + 0.5, 0, 255).astype(np.uint8)


here = os.path.dirname(os.path.abspath(__file__))
src_dir = sys.argv[1]
out = os.path.join(here, 'assets', 'extra')
os.makedirs(out, exist_ok=True)

for name, (top, has_cut) in PHOTOS.items():
    src = np.array(Image.open(os.path.join(src_dir, name + '.jpg')).convert('RGB'))
    h, w, _ = src.shape
    fg = None
    if has_cut:
        cut = np.array(Image.open(os.path.join(src_dir, 'cut_' + name + '.png')).convert('RGBA'))
        rgb, a = cut[..., :3].astype(np.float32), cut[..., 3]
        m = np.repeat((a > 250).astype(np.float32)[..., None], 3, 2)
        res = cv2.matchTemplate(src.astype(np.float32), rgb, cv2.TM_SQDIFF, mask=m)
        x, y = cv2.minMaxLoc(res)[2]
        ch, cw = a.shape
        err = np.abs(src[y:y + ch, x:x + cw].astype(np.float32) - rgb)[m > 0].mean()
        assert err < 2, (name, 'the cut-out does not match the photo', err)
        fg = np.zeros((h, w, 4), np.uint8)
        fg[y:y + ch, x:x + cw, :3] = src[y:y + ch, x:x + cw]
        fg[y:y + ch, x:x + cw, 3] = a
    H = round(w * 5 / 4)
    if top == 'extend':
        colour = src[2, 2].astype(int)
        assert np.abs(src[:3].astype(int) - colour).max() < 6, (name, 'the top row is not flat')
        bg = np.empty((H, w, 3), np.uint8); bg[:] = colour; bg[H - h:] = src
        if fg is not None:
            f2 = np.zeros((H, w, 4), np.uint8); f2[H - h:] = fg; fg = f2
    else:
        assert top + H <= h, (name, 'crop runs off the photo')
        bg = src[top:top + H]
        if fg is not None: fg = fg[top:top + H]
    if name in CLEAN: bg = paint_out_words(bg, fg[..., 3] / 255.0)
    Image.fromarray(bg).save(os.path.join(out, name + '.jpg'), quality=95)
    if fg is not None: Image.fromarray(fg, 'RGBA').save(os.path.join(out, name + '_fg.png'), optimize=True)
    print(name, f'{w} x {H}', 'with the app cut-out' if fg is not None else 'no cut-out')
print('wrote', out)
