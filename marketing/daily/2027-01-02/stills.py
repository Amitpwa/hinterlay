"""Before/after stills for the 2 Jan 2027 reel: the same photo, name and size, drawn ON the person and
BEHIND the person with make_reel.py's Depth scene (no app footage today: the emulator was in use).
Usage: python marketing/daily/2027-01-02/stills.py   (writes before_*.jpg / after_*.jpg next to it)"""
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "..", "tools"))
from make_reel import Depth

T = "app/src/main/assets/templates/"
F = "app/src/main/assets/fonts/"
SHOTS = {
    "wfh": {"word": "ANANYA", "font": F + "anton.ttf", "y": 0.285, "color": "#111111"},
}
for name, s in SHOTS.items():
    base = {"bg": T + name + ".webp", "fg": "marketing/daily/2027-01-02/wfh_fg_clean.png", "delay": -5, **s}
    for tag, front in (("before", True), ("after", False)):
        img = Depth({**base, "front": front}).frame(0, 2)
        img.convert("RGB").save(os.path.join(HERE, f"{tag}_{name}.jpg"), quality=92)
        print("wrote", f"{tag}_{name}.jpg")
