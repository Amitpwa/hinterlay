"""The template cut-out wfh_fg.webp carries a piece of the white cushion to the right of her face, which sat
in front of the name. This writes a copy without it (the app asset is left alone).
Usage: python marketing/daily/2027-01-02/clean_fg.py   (writes wfh_fg_clean.png next to it)"""
import os
import numpy as np
from PIL import Image, ImageFilter
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
fg = Image.open(os.path.join(ROOT, "app/src/main/assets/templates/wfh_fg.webp")).convert("RGBA")
a = np.array(fg)
x0, y0, x1, y1 = 625, 480, 780, 632          # the cushion, above her shoulder
box = a[y0:y1, x0:x1]
white = box[..., :3].min(axis=2) > 150       # cushion is near white; hair and skin are not
mask = Image.fromarray((white * 255).astype("uint8")).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1.5))
keep = 1 - np.array(mask) / 255.0
box[..., 3] = (box[..., 3] * keep).astype("uint8")
Image.fromarray(a).save(os.path.join(HERE, "wfh_fg_clean.png"))
print("wrote wfh_fg_clean.png")
