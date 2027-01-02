"""Render a vertical reel (1080x1920, 30 fps, silent H.264) from a JSON storyboard.

Usage:  python marketing/tools/make_reel.py marketing/daily/<date>/reel.json [--preview]

Scene types (paths are relative to the repo root):
  depth   : {"bg": photo, "fg": RGBA cut-out of the same size, "word": "TEXT", "font": ttf,
             "color": "#fff", "caption": "...", "seconds": 3}
            The word rises in BETWEEN the photo and the cut-out: the same text-behind-subject effect as
            the app (Compositor draws photo -> text -> subject). Slow push-in on both planes together.
            Optional "front": true draws the word ON TOP of the cut-out instead (the "before" of a
            before/after); "y" = top of the word as a share of the height; "delay" below 0 = no rise.
  screen  : {"image": app screenshot or video still, "caption": "...", "seconds": 2}
  video   : {"video": app screen recording (mp4), "caption": "...", "start": 0, "seconds": 4,
             "speed": 1}   start is in source seconds; seconds is the output length; speed 3 = 3x faster
            Optional "crop": [x, y, w, h] of the source, shown "width" px wide (default 960) with rounded
            corners at "place_y" (default 420) over a blurred copy of the first frame: keeps the part that
            matters (the photo being edited) inside Instagram's safe area. Convert screenrecord output to
            constant frame rate first (ffmpeg -vf fps=30): it writes no frames while the screen is still.
  still   : {"image": full-bleed picture (e.g. an app export at 1080x1920), "caption": "...", "seconds": 2,
             "push": 0.04, "before": picture shown first, "before_s": 0.6, "before_caption": "..."}
            With "before", the scene opens on that picture and cuts to "image" (a reveal hook).
  card    : {"lines": ["big", "small", ...], "seconds": 2.5}   black end/title card
Top-level: {"out": "reel.mp4", "scenes": [...]}   ("credit": optional small corner text; the owner asked
for no photo credit, so leave it out)

No audio track on purpose: add a licensed track from the platform's own library when posting.
"""
import io, json, os, subprocess, sys, math
from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H, FPS = 1080, 1920, 30
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
UI_BOLD = "C:/Windows/Fonts/segoeuib.ttf"
UI = "C:/Windows/Fonts/segoeui.ttf"
FADE = 8  # frames of cross-fade between scenes
# Instagram/Shorts safe area: the app draws its header over the top ~270 px and the username, caption and
# buttons over the bottom of the frame and the right edge. Captions stay between these lines.
CAPTION_TOP = 290      # top of a "top" caption pill
CAPTION_BOTTOM = 600   # gap between a "bottom" caption pill and the frame's bottom edge


def path(p):
    return p if os.path.isabs(p) else os.path.join(ROOT, p)


def ease_out(t):
    t = max(0.0, min(1.0, t))
    return 1 - (1 - t) ** 3


def font(p, size):
    return ImageFont.truetype(path(p), size)


def cover(img, w=W, h=H):
    """Scale + centre-crop to fill w x h."""
    s = max(w / img.width, h / img.height)
    img = img.resize((math.ceil(img.width * s), math.ceil(img.height * s)), Image.LANCZOS)
    x, y = (img.width - w) // 2, (img.height - h) // 2
    return img.crop((x, y, x + w, y + h))


def zoom(img, z):
    """Push-in around the centre by factor z (>= 1)."""
    if z <= 1.0001:
        return img
    cw, ch = img.width / z, img.height / z
    x, y = (img.width - cw) / 2, (img.height - ch) / 2
    return img.resize(img.size, Image.BICUBIC, box=(x, y, x + cw, y + ch))


def wrap(draw, text, f, max_w):
    words, lines, cur = text.split(), [], ""
    for w_ in words:
        test = (cur + " " + w_).strip()
        if draw.textlength(test, font=f) <= max_w or not cur:
            cur = test
        else:
            lines.append(cur)
            cur = w_
    if cur:
        lines.append(cur)
    return lines


def caption(frame, text, t, pos="top"):
    """White text on a soft black glass pill: readable on any photo, no hard shadow."""
    if not text:
        return frame
    a = ease_out(t / 0.35)
    f = font(UI_BOLD, 58)
    d = ImageDraw.Draw(frame)
    lines = wrap(d, text, f, W - 220)
    lh = 74
    bw = max(d.textlength(l, font=f) for l in lines) + 80
    bh = lh * len(lines) + 50
    x0 = (W - bw) / 2
    y0 = CAPTION_TOP if pos == "top" else H - CAPTION_BOTTOM - bh
    y0 += (1 - a) * 30
    layer = Image.new("RGBA", frame.size, (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.rounded_rectangle((x0, y0, x0 + bw, y0 + bh), radius=36, fill=(0, 0, 0, int(150 * a)))
    for i, l in enumerate(lines):
        lw = ld.textlength(l, font=f)
        ld.text(((W - lw) / 2, y0 + 22 + i * lh), l, font=f, fill=(255, 255, 255, int(255 * a)))
    return Image.alpha_composite(frame, layer)


def credit(frame, text):
    if not text:
        return frame
    layer = Image.new("RGBA", frame.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    f = font(UI, 28)
    tw = d.textlength(text, font=f)
    d.rounded_rectangle((28, H - 84, 28 + tw + 28, H - 36), radius=24, fill=(0, 0, 0, 110))
    d.text((42, H - 78), text, font=f, fill=(255, 255, 255, 200))
    return Image.alpha_composite(frame, layer)


class Depth:
    def __init__(self, s):
        self.bg = cover(Image.open(path(s["bg"])).convert("RGBA"))
        self.fg = cover(Image.open(path(s["fg"])).convert("RGBA"))
        self.s = s
        self.f = font(s.get("font", "app/src/main/assets/fonts/anton.ttf"), 10)
        # Fit the word to ~92% of the width.
        word = s["word"]
        size = 600
        while size > 60:
            f = font(s.get("font", "app/src/main/assets/fonts/anton.ttf"), size)
            if ImageDraw.Draw(self.bg).textlength(word, font=f) <= W * 0.92:
                break
            size -= 10
        self.f = f
        bbox = ImageDraw.Draw(self.bg).textbbox((0, 0), word, font=f)
        self.tw, self.th, self.ty0 = bbox[2] - bbox[0], bbox[3] - bbox[1], bbox[1]
        self.tx = (W - self.tw) / 2 - bbox[0]

    def frame(self, i, n):
        t = i / FPS
        z = 1.0 + 0.06 * (i / max(1, n - 1))
        rise = ease_out((t - float(self.s.get("delay", 0.15))) / float(self.s.get("rise_s", 0.9)))
        y_end = H * float(self.s.get("y", 0.30)) - self.ty0
        y = y_end + (1 - rise) * 260
        text = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(text).text((self.tx, y), self.s["word"], font=self.f,
                                  fill=self.s.get("color", "#ffffff"))
        if rise < 1:
            text.putalpha(text.getchannel("A").point(lambda v: int(v * min(1, rise * 1.4))))
        if self.s.get("front"):  # the "before" of a before/after: the word ON the subject
            img = Image.alpha_composite(Image.alpha_composite(self.bg, self.fg), text)
        else:
            img = Image.alpha_composite(self.bg, text)
            img = Image.alpha_composite(img, self.fg)
        img = zoom(img, z)
        return caption(img, self.s.get("caption"), t, self.s.get("caption_pos", "bottom"))


class Screen:
    def __init__(self, s):
        self.s = s
        shot = Image.open(path(s["image"])).convert("RGBA")
        self.bg = cover(shot).filter(ImageFilter.GaussianBlur(40))
        self.bg = Image.alpha_composite(self.bg, Image.new("RGBA", (W, H), (0, 0, 0, 120)))
        ph = int(H * 0.70)
        pw = int(shot.width * ph / shot.height)
        shot = shot.resize((pw, ph), Image.LANCZOS)
        mask = Image.new("L", shot.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, pw, ph), radius=48, fill=255)
        self.shot, self.mask = shot, mask

    def frame(self, i, n):
        t = i / FPS
        img = self.bg.copy()
        a = ease_out(t / 0.4)
        x = (W - self.shot.width) // 2
        y = int(H * 0.22 + (1 - a) * 80)
        frame = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        frame.paste(self.shot, (x, y), self.mask)
        border = ImageDraw.Draw(frame)
        border.rounded_rectangle((x, y, x + self.shot.width, y + self.shot.height), radius=48,
                                 outline=(255, 255, 255, 90), width=3)
        img = Image.alpha_composite(img, frame)
        return caption(img, self.s.get("caption"), t)


class Video:
    def __init__(self, s):
        self.s, self.frames = s, None  # decoded on first use and freed when the scene ends (memory)

    def _load(self, n):
        s = self.s
        src = ["ffmpeg", "-v", "error", "-ss", str(s.get("start", 0)), "-i", path(s["video"])]
        speed = f"setpts=PTS/{float(s.get('speed', 1))},fps={FPS}"
        crop = s.get("crop")
        if crop:
            x, y, w, h = crop
            fw = int(s.get("width", 960))
            self.size = (fw, round(h * fw / w))
            vf = f"{speed},crop={w}:{h}:{x}:{y},scale={self.size[0]}:{self.size[1]}"
            first = subprocess.run(src + ["-frames:v", "1", "-f", "image2pipe", "-vcodec", "png", "-"],
                                   capture_output=True, check=True).stdout
            bg = cover(Image.open(io.BytesIO(first)).convert("RGBA")).filter(ImageFilter.GaussianBlur(40))
            self.bg = Image.alpha_composite(bg, Image.new("RGBA", (W, H), (0, 0, 0, 110)))
            self.mask = Image.new("L", self.size, 0)
            ImageDraw.Draw(self.mask).rounded_rectangle((0, 0, self.size[0] - 1, self.size[1] - 1), radius=44, fill=255)
        else:
            self.size = (W, H)
            vf = f"{speed},scale={W}:{H}:force_original_aspect_ratio=increase,crop={W}:{H}"
        raw = subprocess.run(src + ["-vf", vf, "-frames:v", str(n), "-f", "rawvideo", "-pix_fmt", "rgba", "-"],
                             capture_output=True, check=True).stdout
        fsz = self.size[0] * self.size[1] * 4
        self.frames = [raw[k * fsz:(k + 1) * fsz] for k in range(len(raw) // fsz)]

    def frame(self, i, n):
        if self.frames is None:
            self._load(n)
        img = Image.frombuffer("RGBA", self.size, self.frames[min(i, len(self.frames) - 1)], "raw", "RGBA", 0, 1).copy()
        if self.s.get("crop"):
            out = self.bg.copy()
            x, y = (W - self.size[0]) // 2, int(self.s.get("place_y", 420))
            out.paste(img, (x, y), self.mask)
            ImageDraw.Draw(out).rounded_rectangle((x, y, x + self.size[0] - 1, y + self.size[1] - 1), radius=44,
                                                  outline=(255, 255, 255, 80), width=3)
            img = out
        if i == n - 1:
            self.frames = None
        return caption(img, self.s.get("caption"), i / FPS, self.s.get("caption_pos", "top"))


class Still:
    """Full-bleed picture with a slow push-in. With "before", that picture shows first and cuts to "image"."""

    def __init__(self, s):
        self.s = s
        self.img = cover(Image.open(path(s["image"])).convert("RGBA"))
        self.before = cover(Image.open(path(s["before"])).convert("RGBA")) if s.get("before") else None
        self.cut = float(s.get("before_s", 0.6)) if self.before is not None else 0.0

    def frame(self, i, n):
        t, pos = i / FPS, self.s.get("caption_pos", "top")
        if t < self.cut:
            return caption(zoom(self.before, 1 + 0.015 * t / self.cut), self.s.get("before_caption"), t, pos)
        t2, dur = t - self.cut, max(n / FPS - self.cut, 0.1)
        settle = 1 + 0.05 * (1 - ease_out(t2 / 0.35)) if self.before is not None else 1.0  # small pop after the cut
        z = settle * (1 + float(self.s.get("push", 0.04)) * t2 / dur)
        return caption(zoom(self.img, z), self.s.get("caption"), t2, pos)


class Card:
    def __init__(self, s):
        self.s = s

    def frame(self, i, n):
        t = i / FPS
        img = Image.new("RGBA", (W, H), self.s.get("bg", "#000000"))
        d = ImageDraw.Draw(img)
        lines = self.s["lines"]
        sizes = self.s.get("sizes", [150] + [56] * (len(lines) - 1))
        fonts = [font(self.s.get("font", "app/src/main/assets/fonts/anton.ttf"), sizes[0])] + \
                [font(UI_BOLD if k == 1 else UI, sz) for k, sz in enumerate(sizes[1:], 1)]
        heights = [d.textbbox((0, 0), l, font=f)[3] + 30 for l, f in zip(lines, fonts)]
        y = (H - sum(heights)) / 2
        for k, (l, f, h) in enumerate(zip(lines, fonts, heights)):
            a = ease_out((t - 0.12 * k) / 0.45)
            lw = d.textlength(l, font=f)
            c = 255 if k < 2 else 190
            d.text(((W - lw) / 2, y + (1 - a) * 40), l, font=f, fill=(c, c, c, int(255 * a)))
            y += h
        return img


KINDS = {"depth": Depth, "screen": Screen, "video": Video, "still": Still, "card": Card}


def render(board_path, preview=False):
    board = json.load(open(board_path, encoding="utf-8"))
    out = os.path.join(os.path.dirname(board_path), board.get("out", "reel.mp4"))
    scenes = [(KINDS[s["type"]](s), int(round(s["seconds"] * FPS))) for s in board["scenes"]]
    if preview:  # one still per scene, mid-way, for a quick look
        for k, (sc, n) in enumerate(scenes):
            img = credit(sc.frame(n * 2 // 3, n), board.get("credit") if not isinstance(sc, Card) else None)
            img.convert("RGB").save(os.path.join(os.path.dirname(board_path), f"preview_{k}.png"))
        return
    ff = subprocess.Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24",
                           "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-c:v", "libx264",
                           "-preset", "slow", "-crf", "20", "-pix_fmt", "yuv420p",
                           "-movflags", "+faststart", out], stdin=subprocess.PIPE)
    prev_tail = None
    for k, (sc, n) in enumerate(scenes):
        cred = board.get("credit") if not isinstance(sc, Card) else None
        for i in range(n):
            img = credit(sc.frame(i, n), cred)
            if prev_tail is not None and i < FADE:
                img = Image.blend(prev_tail, img, (i + 1) / (FADE + 1))
            ff.stdin.write(img.convert("RGB").tobytes())
            last = img
        prev_tail = last
    ff.stdin.close()
    ff.wait()
    print("wrote", out)


if __name__ == "__main__":
    render(sys.argv[1], "--preview" in sys.argv)
