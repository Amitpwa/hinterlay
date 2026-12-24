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
    Image.fromarray(bg).save(os.path.join(out, name + '.jpg'), quality=95)
    if fg is not None: Image.fromarray(fg, 'RGBA').save(os.path.join(out, name + '_fg.png'), optimize=True)
    print(name, f'{w} x {H}', 'with the app cut-out' if fg is not None else 'no cut-out')
print('wrote', out)
