"""Render an Instagram carousel (1080x1350 JPEGs) from a JSON board, with make_reel.py's Depth and Card scenes.

Usage:  python marketing/tools/make_carousel.py marketing/daily/<date>/carousel.json

Board: {"out": "carousel", "slides": [...]}, writes <out>/01.jpg, 02.jpg, ...
  depth : the make_reel "depth" fields (bg, fg, word, font, color, y) plus
          "title": big label under the picture's word, "note": smaller line below it (both on one pill)
  card  : the make_reel "card" fields (lines, sizes, font)
"""
import json, os, sys
from PIL import Image, ImageDraw
import make_reel as mr

mr.H = 1350  # the template photos are 1080x1350 already, so nothing is cropped
_cover = mr.cover  # its default size was fixed at import, so changing mr.H alone isn't enough
mr.cover = lambda img, w=mr.W, h=mr.H: _cover(img, w, h)
PILL_BOTTOM = 70


def pill(img, title, note):
    d = ImageDraw.Draw(img)
    ft, fn = mr.font(mr.UI_BOLD, 60), mr.font(mr.UI, 40)
    rows = [(l, ft, 76) for l in mr.wrap(d, title, ft, mr.W - 200)]
    rows += [(l, fn, 54) for l in mr.wrap(d, note, fn, mr.W - 200)] if note else []
    bw = max(d.textlength(l, font=f) for l, f, _ in rows) + 90
    bh = sum(h for _, _, h in rows) + 48
    x, y = (mr.W - bw) / 2, mr.H - PILL_BOTTOM - bh
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.rounded_rectangle((x, y, x + bw, y + bh), radius=36, fill=(0, 0, 0, 165))
    y += 20
    for l, f, h in rows:
        ld.text(((mr.W - ld.textlength(l, font=f)) / 2, y), l, font=f, fill="#ffffff")
        y += h
    return Image.alpha_composite(img, layer)


def render(board_path):
    board = json.load(open(board_path, encoding="utf-8"))
    out = os.path.join(os.path.dirname(board_path), board.get("out", "carousel"))
    os.makedirs(out, exist_ok=True)
    for k, s in enumerate(board["slides"], 1):
        # frame(300, 100000): long after every entrance animation, with no push-in yet
        img = mr.KINDS[s["type"]](s).frame(300, 100000)
        if s.get("title"):
            img = pill(img, s["title"], s.get("note"))
        img.convert("RGB").save(os.path.join(out, f"{k:02d}.jpg"), quality=93)
    print("wrote", len(board["slides"]), "slides to", out)


if __name__ == "__main__":
    render(sys.argv[1])
