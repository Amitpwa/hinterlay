"""Trend-tutorial reel: hook (the finished result) -> "the usual way vs Hinterlay" card -> real screen recording of the
steps, sped up -> the result again -> end card. 1080x1920, 30 fps, H.264 + an original synthesised beat (AAC).
Also writes a 4:5 LinkedIn cut (1080x1350, the centre band of the same frames) when "linkedin" is set.

Usage:  python marketing/tools/make_trend_reel.py marketing/trends/<date>/<reel>/reel.json [--preview]

Storyboard (paths relative to the repo root; every "seconds" is rounded to the 0.5 s beat so cuts land on the beat):
  {"out": "reel.mp4", "linkedin": "reel-4x5.mp4", "bpm": 120, "scenes": [
    {"type": "hook", "seconds": 1.5, "image": export.jpg | "video": export.mp4, "video_start": 0,
     "before": plain photo, "before_s": 0.5, "title": "Name behind you", "sub": "the trend, in 2 steps", "title_y": 1330},
    {"type": "versus", "seconds": 2, "theirs_label": "The usual way", "theirs": ["step", ...],
     "ours_label": "In Hinterlay", "ours": ["step", ...]},
    {"type": "rec", "video": cfr recording, "start": 3.0, "end": 9.0, "seconds": 2.5, "crop": [x, y, w, h],
     "step": 1, "total": 2, "label": "Open your photo", "taps": [source seconds, ...]},
    {"type": "result", "seconds": 1.5, "image" | "video": ..., "caption": "Done."},
    {"type": "end", "seconds": 2.5, "title": "Free on Google Play", "ask": "Send this to a friend who edits"}]}
Output paths are relative to the storyboard's folder.

Style: the landing page's (white, black ink, Geist + Instrument Serif, rounded cards, soft shadows, no purple, no glow).
Safe area: text stays between y 290 and y 1560 (Instagram's header, caption and buttons cover the rest), which is
also inside the 4:5 band (y 285..1635). Sound: original, synthesised here (no samples, no licences); hits on the cuts,
a tick on every tap, a boom on the reveal, a chime on the end card.
"""
import json, math, os, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H, FPS, BEAT = 1080, 1920, 30, 0.5
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
FONTS = os.path.join(os.path.dirname(__file__), "fonts")
SERIF_TTF = os.path.join(ROOT, "app/src/main/assets/fonts/instrument_serif.ttf")
INK, SOFT, GREY, LINE = (17, 17, 17), (95, 96, 104), (139, 139, 146), (230, 231, 234)
LI_Y0 = 285  # top of the 4:5 band


def P(p):
    return p if os.path.isabs(p) else os.path.join(ROOT, p)


_fc = {}


def sans(size, w=600):
    k = ("s", size, w)
    if k not in _fc:
        _fc[k] = ImageFont.truetype(os.path.join(FONTS, f"Geist-{w}.ttf"), size)
    return _fc[k]


def serif(size):
    k = ("r", size)
    if k not in _fc:
        _fc[k] = ImageFont.truetype(SERIF_TTF, size)
    return _fc[k]


def clamp(x, a=0.0, b=1.0):
    return max(a, min(b, x))


def prog(t, a, b):
    return clamp((t - a) / (b - a))


def out_expo(k):
    return 1 if k >= 1 else 1 - 2 ** (-10 * k)


def out_cubic(k):
    return 1 - (1 - k) ** 3


def spring(t, t0, f=2.2, d=7.0):
    k = t - t0
    return 0.0 if k <= 0 else 1 - math.exp(-d * k) * math.cos(f * 2 * math.pi * k)


def cover(img, w=W, h=H):
    s = max(w / img.width, h / img.height)
    img = img.resize((math.ceil(img.width * s), math.ceil(img.height * s)), Image.LANCZOS)
    x, y = (img.width - w) // 2, (img.height - h) // 2
    return img.crop((x, y, x + w, y + h))


def grid_bg():
    bg = Image.new("RGB", (W, H), (255, 255, 255))
    d = ImageDraw.Draw(bg)
    for x in range(0, W, 80):
        d.line([(x, 0), (x, H)], fill=(243, 243, 245))
    for y in range(0, H, 80):
        d.line([(0, y), (W, y)], fill=(243, 243, 245))
    return bg


BG = None


def shadow_card(base, box, r, alpha=38, blur=40, dy=18):
    x0, y0, x1, y1 = box
    sh = Image.new("L", (W, H), 0)
    ImageDraw.Draw(sh).rounded_rectangle((x0, y0 + dy, x1, y1 + dy), r, fill=alpha)
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    base.paste(Image.new("RGB", (W, H), (26, 33, 51)), (0, 0), sh)


def rounded_paste(base, img, xy, r, border=True):
    m = Image.new("L", img.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, img.width - 1, img.height - 1), r, fill=255)
    base.paste(img, xy, m)
    if border:
        ImageDraw.Draw(base).rounded_rectangle((xy[0], xy[1], xy[0] + img.width - 1, xy[1] + img.height - 1), r, outline=LINE, width=2)


def text_w(f, s):
    b = f.getbbox(s) if s else (0, 0, 0, 0)
    return b[2] - b[0]


def rise_text(base, s, f, x, y, k, fill=INK, anchor="ls"):
    """Text that rises out of its own line (masked), k 0..1. (x, y) = baseline start, or baseline centre for "ms"."""
    if k <= 0:
        return
    asc, desc = f.getmetrics()
    tw = text_w(f, s) + 20
    layer = Image.new("RGBA", (tw + 40, asc + desc + 20), (0, 0, 0, 0))
    ImageDraw.Draw(layer).text((20, 10 + asc), s, font=f, fill=fill + (255,), anchor="ls")
    dy = int((1 - out_expo(k)) * (asc + desc))
    cut = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    if dy < layer.height:
        cut.paste(layer.crop((0, 0, layer.width, layer.height - dy)), (0, dy))
    if anchor == "ms":
        x -= tw / 2
    base.paste(cut, (int(x) - 20, int(y) - asc - 10), cut)


def pill(base, s, f, cx, cy, k=1.0, dark=False, pad=(34, 18)):
    if k <= 0:
        return
    tw = text_w(f, s)
    asc, desc = f.getmetrics()
    w, h = tw + pad[0] * 2, asc + desc + pad[1] * 2 - 6
    layer = Image.new("RGBA", (w + 80, h + 80), (0, 0, 0, 0))
    sh = Image.new("L", layer.size, 0)
    ImageDraw.Draw(sh).rounded_rectangle((40, 52, 40 + w, 52 + h), h // 2, fill=60)
    sh = sh.filter(ImageFilter.GaussianBlur(14))
    layer.paste(Image.new("RGBA", layer.size, (26, 33, 51, 255)), (0, 0), sh)
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle((40, 40, 40 + w, 40 + h), h // 2, fill=(INK if dark else (255, 255, 255)) + (255,))
    d.text((40 + w // 2, 40 + h // 2 + 2), s, font=f, fill=((255, 255, 255) if dark else INK) + (255,), anchor="mm")
    sc = 0.7 + 0.3 * min(1.15, k)
    if abs(sc - 1) > 1e-3:
        layer = layer.resize((max(1, int(layer.width * sc)), max(1, int(layer.height * sc))), Image.LANCZOS)
    a = layer.split()[3].point(lambda v: int(v * clamp(k * 1.6)))
    layer.putalpha(a)
    base.paste(layer, (int(cx - layer.width / 2), int(cy - layer.height / 2)), layer)


# ---------------- frame sources ----------------
def read_frames(video, start, dur, speed=1.0, crop=None, size=None, n=None):
    """Decode `dur` source seconds from `start`, sped up by `speed`, as PIL frames at 30 fps."""
    vf = [f"setpts=(PTS-STARTPTS)/{speed}", f"fps={FPS}"]
    if crop:
        x, y, w, h = crop
        vf.append(f"crop={w}:{h}:{x}:{y}")
    tw, th = size
    vf.append(f"scale={tw}:{th}:flags=lanczos")
    cmd = ["ffmpeg", "-v", "error", "-ss", f"{start}", "-t", f"{dur}", "-i", P(video), "-vf", ",".join(vf), "-f", "rawvideo", "-pix_fmt", "rgb24", "-"]
    raw = subprocess.run(cmd, capture_output=True, check=True).stdout
    step = tw * th * 3
    fs = [Image.frombytes("RGB", (tw, th), raw[i:i + step]) for i in range(0, len(raw) - step + 1, step)]
    if n is not None:
        while len(fs) < n:
            fs.append(fs[-1])
        fs = fs[:n]
    return fs


def media_frames(s, n, size=(W, H)):
    if "video" in s:
        info = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height", "-of", "csv=p=0", P(s["video"])],
                              capture_output=True, text=True).stdout.strip().split(",")
        sw, sh = int(info[0]), int(info[1])
        sc = max(size[0] / sw, size[1] / sh)
        cw, ch = min(sw, round(size[0] / sc)), min(sh, round(size[1] / sc))
        sp = s.get("speed", 1)
        return read_frames(s["video"], s.get("video_start", 0), n / FPS * sp + 0.2, sp, crop=((sw - cw) // 2, (sh - ch) // 2, cw, ch), size=size, n=n)
    img = cover(Image.open(P(s["image"])).convert("RGB"), *size)
    return [img] * n


def punch(img, k):
    """slight zoom that settles: the cut 'lands' on the beat"""
    z = 1 + 0.045 * math.exp(-k * 8)
    if z < 1.001:
        return img
    big = img.resize((int(W * z), int(H * z)), Image.LANCZOS)
    x, y = (big.width - W) // 2, (big.height - H) // 2
    return big.crop((x, y, x + W, y + H))


# ---------------- scenes ----------------
class Hook:
    def __init__(self, s, n):
        self.s, self.n = s, n
        self.after = media_frames(s, n)
        self.before = cover(Image.open(P(s["before"])).convert("RGB")) if s.get("before") else None
        self.bn = int(s.get("before_s", 0.5) * FPS) if self.before else 0

    def frame(self, i):
        t = i / FPS
        img = self.before.copy() if i < self.bn else punch(self.after[i].copy(), (i - self.bn) / FPS)
        ty = self.s.get("title_y", 1330)  # low by default: the photo's own text sits near the top
        pill(img, self.s["title"], sans(64, 600), W / 2, ty, spring(t, 0.05, 1.8, 7))
        if self.s.get("sub"):
            pill(img, self.s["sub"], serif(56), W / 2, ty + 115, spring(t, 0.2, 1.8, 7), dark=True, pad=(32, 12))
        return img


class Versus:
    def __init__(self, s, n):
        self.s, self.n = s, n

    def frame(self, i):
        t = i / FPS
        img = BG.copy()
        d = ImageDraw.Draw(img)
        th, ou = self.s["theirs"], self.s["ours"]
        rise_text(img, self.s.get("theirs_label", "The usual way"), sans(44, 500), 110, 420, prog(t, 0, .25), SOFT)
        rise_text(img, f"{len(th)} steps", sans(150, 600), 104, 585, prog(t, .05, .35), GREY)
        y = 650
        for j, st in enumerate(th):
            rise_text(img, f"{j + 1}   {st}", sans(34, 500), 114, y + 44, prog(t, .1 + j * .06, .3 + j * .06), GREY)
            y += 58
        strike = out_cubic(prog(t, .55, .8))
        if strike > 0:
            d.line([(100, 535), (100 + 580 * strike, 535)], fill=INK, width=8)
        y2 = 700 + 58 * len(th) + 40
        t2 = t - .75
        if t2 > 0:
            d.line([(110, y2 - 50), (110 + (W - 220) * out_cubic(prog(t2, 0, .3)), y2 - 50)], fill=LINE, width=2)
        rise_text(img, self.s.get("ours_label", "In Hinterlay"), sans(44, 500), 110, y2 + 10, prog(t2, 0, .25), INK)
        rise_text(img, f"{len(ou)} step{'s' if len(ou) > 1 else ''}", serif(200), 100, y2 + 200, prog(t2, .05, .35), INK)
        x = 110
        for j, st in enumerate(ou):
            f = sans(36, 600)
            w = text_w(f, st) + 68
            pill(img, st, f, x + w / 2, y2 + 290, spring(t, 1.05 + j * .1, 2, 7.5), dark=True, pad=(34, 16))
            x += w + 16
        return img


class Rec:
    BOX = (80, 450, W - 80, 1560)  # where the recording card may sit

    def __init__(self, s, n):
        self.s, self.n = s, n
        x, y, w, h = s["crop"]
        bw, bh = self.BOX[2] - self.BOX[0], self.BOX[3] - self.BOX[1]
        sc = min(bw / w, bh / h)
        self.size = (int(w * sc) // 2 * 2, int(h * sc) // 2 * 2)
        self.pos = (self.BOX[0] + (bw - self.size[0]) // 2, self.BOX[1] + (bh - self.size[1]) // 2)
        self.speed = (s["end"] - s["start"]) / (n / FPS)
        self.frames = read_frames(s["video"], s["start"], s["end"] - s["start"] + .1, self.speed, crop=s["crop"], size=self.size, n=n)
        self.card = BG.copy()
        shadow_card(self.card, (self.pos[0], self.pos[1], self.pos[0] + self.size[0], self.pos[1] + self.size[1]), 40)

    def frame(self, i):
        t = i / FPS
        img = self.card.copy()
        rounded_paste(img, self.frames[i], self.pos, 40)
        s = self.s
        pill(img, f"{s['step']}/{s['total']}", sans(30, 600), 146, 334, spring(t, 0, 2, 8) if s["step"] == 1 else 1, dark=True, pad=(22, 12))
        rise_text(img, s["label"], sans(58, 600), 214, 355, prog(t, 0, .35))
        if self.speed > 1.25:
            lab = f"{self.speed:.0f}x" if self.speed >= 2 else f"{self.speed:.1f}x"
            pill(img, lab, sans(30, 600), W - 146, 334, prog(t, 0, .35), pad=(22, 12))  # header row: never covers the app
        return img


class Result:
    def __init__(self, s, n):
        self.s, self.n = s, n
        self.after = media_frames(s, n)

    def frame(self, i):
        t = i / FPS
        img = punch(self.after[i].copy(), t)
        pill(img, self.s.get("caption", "Done."), sans(60, 600), W / 2, 1470, spring(t, .05, 1.8, 7), dark=True)
        return img


class End:
    def __init__(self, s, n):
        self.s, self.n = s, n
        self.icon = None
        for cand in ("store/icon-512.png",):
            if os.path.exists(P(cand)):
                self.icon = Image.open(P(cand)).convert("RGBA").resize((180, 180), Image.LANCZOS)
                break

    def frame(self, i):
        t = i / FPS
        img = BG.copy()
        if self.icon is not None:
            k = spring(t, 0, 1.6, 6.5)
            if k > 0:
                sz = max(1, int(180 * (0.8 + 0.2 * min(1, k))))
                ic = self.icon.resize((sz, sz), Image.LANCZOS)
                m = Image.new("L", (sz, sz), 0)
                ImageDraw.Draw(m).rounded_rectangle((0, 0, sz - 1, sz - 1), int(sz * .23), fill=int(255 * clamp(k * 2)))
                shadow_card(img, (W // 2 - sz // 2, 560 - sz // 2, W // 2 + sz // 2, 560 + sz // 2), int(sz * .23), 30, 24, 10)
                img.paste(ic, (W // 2 - sz // 2, 560 - sz // 2), m)
        rise_text(img, "Hinterlay", sans(96, 600), W / 2, 800, prog(t, .12, .45), INK, anchor="ms")
        rise_text(img, self.s.get("title", "Free on Google Play"), serif(86), W / 2, 905, prog(t, .22, .55), GREY, anchor="ms")
        if self.s.get("ask"):
            pill(img, self.s["ask"], sans(40, 600), W / 2, 1100, spring(t, .45, 2, 7), dark=True, pad=(40, 22))
        if self.s.get("small"):
            ImageDraw.Draw(img).text((W / 2, 1230), self.s["small"], font=sans(30, 400), fill=GREY, anchor="ms")
        return img


KINDS = dict(hook=Hook, versus=Versus, rec=Rec, result=Result, end=End)

# ---------------- sound (original, synthesised) ----------------
SR = 44100
rng = np.random.default_rng(3)


def _t(n):
    return np.arange(n) / SR


def _filt(x, lo=None, hi=None):
    from scipy.signal import butter, sosfilt
    if lo and hi:
        return sosfilt(butter(2, [lo, hi], "band", fs=SR, output="sos"), x)
    if lo:
        return sosfilt(butter(2, lo, "high", fs=SR, output="sos"), x)
    return sosfilt(butter(2, hi, "low", fs=SR, output="sos"), x)


def score(total, bpm, cuts, taps, marks):
    """120 BPM A minor groove from the second scene to the end card; hits: cuts (whoosh), taps (tick), marks."""
    N = int(total * SR)
    mix = np.zeros((N, 2))
    beat = 60 / bpm

    def add(at, sig, g=1.0, pan=0.0):
        i = int(at * SR)
        if i >= N or i < 0:
            return
        if sig.ndim == 1:
            a = (pan + 1) * np.pi / 4
            sig = np.stack([sig * np.cos(a), sig * np.sin(a)], 1)
        sig = sig[: N - i] * g
        mix[i:i + len(sig)] += sig

    n = int(.4 * SR); t = _t(n)
    kick = np.sin(2 * np.pi * np.cumsum(45 + 110 * np.exp(-t * 28)) / SR) * np.exp(-t * 7.5)
    n = int(.05 * SR); hat = _filt(rng.standard_normal(n), lo=7000) * np.exp(-_t(n) * 70)
    n = int(.22 * SR); t = _t(n)
    clap = _filt(rng.standard_normal(n), 900, 5000) * (np.exp(-t * 18) + .6 * np.exp(-t * 120)) * .5
    chords = [[57, 60, 64, 71], [53, 57, 60, 67], [48, 55, 60, 64], [55, 59, 62, 67]]
    roots = [45, 41, 36, 43]
    hz = lambda m: 440 * 2 ** ((m - 69) / 12)
    g0 = cuts[1] if len(cuts) > 1 else 0
    g1 = cuts[-1]
    for e in range(int(total / beat * 2)):
        tt = e * beat / 2
        b, off = divmod(e, 2)
        ci = int(tt // (beat * 4)) % 4
        groove = g0 - .01 <= tt < g1
        if groove:
            if not off:
                add(tt, kick, .85)
            add(tt, hat, .12 if off else .05, .3 if off else -.2)
            if not off and b % 2 == 1:
                add(tt, clap, .35)
            n = int(beat / 2 * SR); t = _t(n)
            f = hz(roots[ci] + (12 if off and b % 2 else 0))
            add(tt, np.tanh(1.6 * (np.sin(2 * np.pi * f * t) + .3 * np.sin(4 * np.pi * f * t))) * np.exp(-t * 3.2) * .5, .5)
        notes = chords[ci] + [chords[ci][1] + 12]
        n = int(.3 * SR); t = _t(n)
        f = hz(notes[e % len(notes)] + 12)
        add(tt, _filt((2 * ((t * f) % 1) - 1) * np.exp(-t * 12), hi=2600 if groove else 1500), .07 if groove else .05, .35 * math.sin(e * .9))
    for b in range(int(math.ceil(total / (beat * 4)))):
        t0 = b * beat * 4
        n = int(min(beat * 4 + .3, total - t0) * SR)
        if n <= 0:
            continue
        t = _t(n)
        x = sum((2 * ((t * hz(m)) % 1) - 1) for m in chords[b % 4]) / 4
        add(t0, _filt(x, hi=1400) * np.minimum(1, t / .4) * np.minimum(1, (n / SR - t) / .3), .13)
    for c in cuts[1:]:
        n = int(.35 * SR); t = _t(n)
        add(c - .3, _filt(rng.standard_normal(n), 600, 5000) * np.sin(np.pi * t / .35) ** 2 * .5, .45, .2)
    for tp in taps:
        n = int(.05 * SR); t = _t(n)
        add(tp, (np.sin(2 * np.pi * 2400 * t) * .6 + .4 * _filt(rng.standard_normal(n), lo=3000)) * np.exp(-t * 150), .3)
    for t0, kind in marks:
        if kind == "strike":
            n = int(.25 * SR); t = _t(n)
            add(t0, _filt(rng.standard_normal(n), 300, 3000) * np.exp(-t * 14), .35)
        elif kind == "boom":
            n = int(1.1 * SR); t = _t(n)
            add(t0, np.sin(2 * np.pi * np.cumsum(38 + 70 * np.exp(-t * 9)) / SR) * np.exp(-t * 3.5), .7)
        elif kind == "pop":
            n = int(.1 * SR); t = _t(n)
            add(t0, np.sin(2 * np.pi * np.cumsum(300 + 700 * np.exp(-t * 60)) / SR) * np.exp(-t * 40), .35)
        elif kind == "chime":
            n = int(2 * SR); t = _t(n)
            add(t0, sum(a * np.sin(2 * np.pi * 1760 * r * t) * np.exp(-t * dd) for r, a, dd in [(1, 1, 1.8), (2.76, .4, 3), (5.4, .2, 5)]) * .25, .6)
    mix = np.tanh(mix * 1.3) / 1.3
    fo = int(.4 * SR)
    mix[-fo:] *= np.linspace(1, 0, fo)[:, None]
    mix *= .89 / max(1e-6, np.abs(mix).max())
    return (mix * 32767).astype(np.int16)


# ---------------- render ----------------
def render(board, preview=False):
    global BG
    BG = grid_bg()
    b = json.load(open(board, encoding="utf-8"))
    here = os.path.dirname(os.path.abspath(board))
    scenes, t0, cuts, taps, marks = [], 0.0, [], [], []
    for s in b["scenes"]:
        secs = max(BEAT, round(s["seconds"] / BEAT) * BEAT)
        n = int(round(secs * FPS))
        cuts.append(t0)
        sc = KINDS[s["type"]](s, n)
        scenes.append((sc, n))
        if s["type"] == "rec":
            taps += [t0 + (tp - s["start"]) / sc.speed for tp in s.get("taps", []) if s["start"] <= tp <= s["end"]]
        if s["type"] == "versus":
            marks += [(t0 + .55, "strike"), (t0 + .8, "boom"), (t0 + 1.05, "pop"), (t0 + 1.15, "pop")]
        if s["type"] == "hook" and s.get("before"):
            marks.append((t0 + s.get("before_s", .5), "boom"))
        if s["type"] == "end":
            marks.append((t0 + .45, "chime"))
        t0 += secs
    if preview:
        for k, (sc, n) in enumerate(scenes):
            sc.frame(min(n - 1, int(n * .7))).save(os.path.join(here, f"preview_{k}.png"))
        print("previews written")
        return
    from scipy.io import wavfile
    wav = os.path.join(here, "_score.wav")
    wavfile.write(wav, SR, score(t0, b.get("bpm", 120), cuts, taps, marks))
    outs = [(os.path.join(here, b["out"]), None)]
    if b.get("linkedin"):
        outs.append((os.path.join(here, b["linkedin"]), (0, LI_Y0, W, LI_Y0 + 1350)))
    procs = []
    for path_, box in outs:
        w, h = (W, H) if box is None else (box[2] - box[0], box[3] - box[1])
        procs.append((subprocess.Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{w}x{h}", "-r", str(FPS), "-i", "-",
                                        "-i", wav, "-map", "0:v", "-map", "1:a", "-c:v", "libx264", "-preset", "slow", "-crf", "18", "-pix_fmt", "yuv420p",
                                        "-c:a", "aac", "-b:a", "192k", "-shortest", "-movflags", "+faststart", path_], stdin=subprocess.PIPE), box))
    for sc, n in scenes:
        for i in range(n):
            fr = sc.frame(i)
            for p, box in procs:
                p.stdin.write((fr if box is None else fr.crop(box)).tobytes())
    for p, _ in procs:
        p.stdin.close()
        p.wait()
    os.remove(wav)
    print(f"wrote {', '.join(os.path.basename(o) for o, _ in outs)}  ({t0:.1f} s, {len(taps)} taps, cuts at {cuts})")


if __name__ == "__main__":
    render(sys.argv[1], "--preview" in sys.argv)
