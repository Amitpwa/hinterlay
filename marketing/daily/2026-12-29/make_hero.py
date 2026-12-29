"""Builds hero_before.jpg / hero.jpg for today's reveal: NAME + 2027 between the template photo and its cut-out.
Run from the repo root: python marketing/daily/2026-12-29/make_hero.py"""
import os, sys
sys.path.insert(0, os.path.join("marketing", "tools"))
from make_reel import cover, font, path, W, H
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
T, F = "app/src/main/assets/templates/lol", "app/src/main/assets/fonts/titan_one.ttf"
bg = cover(Image.open(path(T + ".webp")).convert("RGBA"))
fg = cover(Image.open(path(T + "_fg.webp")).convert("RGBA"))
text = Image.new("RGBA", (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(text)


def line(word, width, top):
    size = 700
    while d.textlength(word, font=font(F, size)) > width:
        size -= 4
    f = font(F, size)
    x0, y0, x1, y1 = d.textbbox((0, 0), word, font=f)
    d.text(((W - (x1 - x0)) / 2 - x0, top - y0), word, font=f, fill="#111111")
    return top + y1 - y0


bottom = line("2027", 330, 285)
line("NAME", W * 0.90, bottom + 26)
bg.convert("RGB").save(os.path.join(HERE, "hero_before.jpg"), quality=93)
Image.alpha_composite(Image.alpha_composite(bg, text), fg).convert("RGB").save(os.path.join(HERE, "hero.jpg"), quality=93)
