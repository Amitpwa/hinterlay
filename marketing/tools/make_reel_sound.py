"""Original soundtrack for a reel, synthesised from scratch (no samples, no licences), timed to its storyboard.

    python marketing/tools/make_reel_sound.py marketing/daily/<date>/reel.json [--seed N]

Reads the same storyboard as make_reel.py and works out where every scene starts (each scene is
round(seconds * 30) frames; the cross-fades do not shorten anything) and where the reveals happen inside scenes
(a depth word landing behind the subject, a still cutting from "before" to "after"). Writes, next to the reel:
  <out>-sound.mp4   the reel's video stream copied as is + the soundtrack (AAC 192 kb/s, about -14 LUFS)
The reel itself is never touched. The WAV goes to a temporary file.

Same synths and mix as marketing/showreel/make_score.py (the showreel's score), so every reel shares one house
sound: 120 BPM, A minor (Am F C G), transposed per reel (--seed, default: the kit's date).
  music : a half-time beat, pad and arpeggio under the hook (on G); the full beat drops ON the first reveal (the
          grid is shifted so a kick lands there and the chord resolves to Am) with a swell before it and a crash on
          it; stops for the end card, which gets the outro chord and a bell arpeggio. Mixed for phone speakers:
          kick click, bass harmonics, less sub-bass, more presence (measure: loudness above 300 Hz vs full band).
  sound : a whoosh into every cut, a tick when a caption appears, a lift + pop when a word rises in behind the
          subject, an impact on a before/after cut, a riser into the end card and a chime on it.
"""
import datetime
import json
import math
import os
import re
import subprocess
import sys
import tempfile
import zlib

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, sosfilt

SR = 48000
FPS = 30
BEAT = 60 / 120
BAR = 4 * BEAT
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
rng = np.random.default_rng(7)


def t_(n):
    return np.arange(n) / SR


def lp(x, hz, order=2):
    return sosfilt(butter(order, min(hz, SR / 2 - 100), "low", fs=SR, output="sos"), x)


def hp(x, hz, order=2):
    return sosfilt(butter(order, hz, "high", fs=SR, output="sos"), x)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, min(hi, SR / 2 - 100)], "band", fs=SR, output="sos"), x)


def note_hz(n):
    return 440.0 * 2 ** ((n - 69) / 12)


# ---------------- instruments (as in make_score.py) ----------------
def saw(f, n, detune=0.0):
    t = t_(n)
    out = 0
    for d in (-detune, 0, detune):
        out = out + (2 * ((t * f * (1 + d)) % 1.0) - 1)
    return out / 3


def kick(n=int(.42 * SR)):
    """the showreel's kick plus a beater click and a 190 Hz knock: phone speakers can't play the 45-150 Hz body,
    so without these the beat disappears on a phone."""
    t = t_(n)
    f = 45 + 110 * np.exp(-t * 28)
    body = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 7.5)
    click = bp(rng.standard_normal(n), 1800, 6000) * np.exp(-t * 380) * .9
    knock = np.sin(2 * np.pi * 190 * t) * np.exp(-t * 38) * .45
    return body + click + knock


def hat(open_=False):
    n = int((.22 if open_ else .06) * SR)
    return hp(rng.standard_normal(n), 7000) * np.exp(-t_(n) * (20 if open_ else 70))


def clap(n=int(.25 * SR)):
    t = t_(n)
    e = np.exp(-t * 18)
    for k in (0.0, 0.011, 0.022):
        e += 0.6 * np.exp(-np.clip(t - k, 0, None) * 120) * (t >= k)
    return bp(rng.standard_normal(n), 900, 5000) * e * 0.5


def pluck(f, n=int(.32 * SR), bright=3500):
    t = t_(n)
    return lp(saw(f, n, .003) + 0.5 * np.sin(2 * np.pi * f * 2 * t), bright) * np.exp(-t * 11)


def bass(f, n):
    """more upper harmonics than the showreel's bass, so a phone still hears the bass line (missing fundamental)."""
    t = t_(n)
    x = np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 2 * t + .3) + 0.25 * np.sin(2 * np.pi * f * 3 * t + .7)
    return np.tanh(2.2 * x) * np.minimum(1, t / .005) * np.exp(-t * 3.2) * 0.55


def pad(freqs, n, cut=1800):
    t = t_(n)
    x = sum(saw(f, n, .004) for f in freqs) / len(freqs)
    return lp(x, cut, 2) * np.minimum(1, t / .6) * np.minimum(1, (n / SR - t) / .5)


def bell(f, n=int(2.4 * SR)):
    t = t_(n)
    parts = [(1, 1, 1.6), (2.76, .45, 2.6), (5.4, .25, 4), (8.9, .12, 6)]
    return sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * d) for r, a, d in parts) * np.minimum(1, t / .003) * 0.4


# ---------------- effects (as in make_score.py) ----------------
def whoosh(dur=.5, lo=300, hi=3500, rise=False):
    n = int(dur * SR)
    k = t_(n) / dur
    centre = lo * (hi / lo) ** (k if rise else np.sin(np.pi * k))
    x = rng.standard_normal(n)
    out = np.zeros(n)
    for b in np.geomspace(lo, hi, 6):
        out += bp(x, b / 1.4, b * 1.4) * np.exp(-(np.log(centre / b)) ** 2 / .35)
    return out * (k ** 2.5 if rise else np.sin(np.pi * k) ** 1.5) * .5


def pop(f0=900, f1=280, dur=.09):
    n = int(dur * SR)
    t = t_(n)
    f = f1 + (f0 - f1) * np.exp(-t * 60)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 40) + .3 * np.exp(-t * 900) * rng.standard_normal(n)


def tick(f=3200, dur=.03):
    n = int(dur * SR)
    t = t_(n)
    return (np.sin(2 * np.pi * f * t) * .6 + .4 * hp(rng.standard_normal(n), 4000)) * np.exp(-t * 180)


def impact():
    n = int(1.4 * SR)
    t = t_(n)
    f = 38 + 60 * np.exp(-t * 9)
    boom = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 3.2)
    return boom + lp(rng.standard_normal(n), 2500) * np.exp(-t * 14) * .4


def riser(dur):
    n = int(dur * SR)
    k = t_(n) / dur
    tone = np.sin(2 * np.pi * np.cumsum(220 * 2 ** (2.5 * k)) / SR) * .25
    return (tone + hp(rng.standard_normal(n), 2000) * .35) * k ** 2


class Mix:
    def __init__(self, dur):
        self.N = int(round(dur * SR))
        self.music = np.zeros((self.N, 2))
        self.sfx = np.zeros((self.N, 2))
        self.send = np.zeros((self.N, 2))

    def add(self, buf, at, sig, gain=1.0, pan=0.0, send=0.0):
        """mix a mono or stereo signal at `at` seconds (may start before 0); pan -1..1, equal power."""
        i = int(round(at * SR))
        if sig.ndim == 1:
            a = (pan + 1) * np.pi / 4
            sig = np.stack([sig * np.cos(a), sig * np.sin(a)], 1)
        if i < 0:
            sig, i = sig[-i:], 0
        if i >= self.N or not len(sig):
            return
        sig = sig[: self.N - i] * gain
        buf[i:i + len(sig)] += sig
        if send:
            self.send[i:i + len(sig)] += sig * send


def timeline(board):
    """scene start times exactly as make_reel.py lays them out."""
    t, out = 0.0, []
    for s in board["scenes"]:
        n = int(round(float(s["seconds"]) * FPS))
        out.append({"s": s, "start": t, "dur": n / FPS})
        t += n / FPS
    return out, t


def cue_list(scenes):
    """(time, kind, gain) for every sound effect, plus the first reveal (where the beat drops)."""
    cues, reveal = [], None
    for k, sc in enumerate(scenes):
        s, t0, kind = sc["s"], sc["start"], sc["s"]["type"]
        if k and kind != "card":
            cues.append((t0, "whoosh", 1.0))
        if kind != "card" and (s.get("before_caption") or (s.get("caption") and not s.get("before"))):
            cues.append((t0 + .06, "tick", .8))
        rev = None
        if kind == "depth" and float(s.get("delay", .15)) >= 0:
            d, r = float(s.get("delay", .15)), float(s.get("rise_s", .9))
            cues.append((t0 + d, "lift", 1.0))
            rev = t0 + d + .55 * r  # the word has mostly landed behind the subject
            cues.append((rev, "pop", 1.0))
        elif kind == "still" and s.get("before"):
            rev = t0 + float(s.get("before_s", .6))
            cues.append((rev, "impact", 1.0))
            if s.get("caption"):
                cues.append((rev + .04, "tick", .7))
        elif kind == "card":
            cues.append((t0, "riser", 1.0))
            cues.append((t0, "chime", 1.0))
        if reveal is None and rev is not None:
            reveal = rev
    return cues, reveal


def score(board_path, seed):
    global rng
    rng = np.random.default_rng(seed)
    board = json.load(open(board_path, encoding="utf-8"))
    scenes, dur = timeline(board)
    cues, reveal = cue_list(scenes)
    card = next((sc["start"] for sc in scenes if sc["s"]["type"] == "card"), dur)
    nxt = scenes[1]["start"] if len(scenes) > 1 else dur
    drop = min(reveal if reveal is not None else nxt, nxt)
    drop = min(drop, card)
    up = [0, -2, 3, -4, 1, 5, -3][seed % 7]  # transpose per reel: same style, not the same song
    chords = [[n + up for n in c] for c in ([57, 60, 64, 71], [53, 57, 60, 67], [48, 55, 60, 64], [55, 59, 62, 67])]
    roots = [n + up for n in (45, 41, 36, 43)]
    m = Mix(dur)

    def chord(t):  # bars counted from the drop: the bar before it is G, the drop itself is Am
        return math.floor((t - drop) / BAR + 1e-9) % 4

    # pad, one chord per bar, up to the end card
    b0 = math.floor(-drop / BAR)
    for b in range(b0, int((card - drop) / BAR) + 1):
        t0 = drop + b * BAR
        if t0 >= card:
            break
        start, length = max(0.0, t0), min(t0 + BAR + .4, card + .3) - max(0.0, t0)
        if length > .1:
            m.add(m.music, start, pad([note_hz(n) for n in chords[chord(t0)]], int(length * SR), 1300 if t0 < drop else 2300),
                  .12 if t0 < drop else .16, send=.35)

    # eighth-note grid aligned to the drop
    i0 = math.floor(-drop / (BEAT / 2))
    for i in range(i0, int((card - drop) / (BEAT / 2)) + 1):
        tt = drop + i * BEAT / 2
        if tt < 0 or tt >= card:
            continue
        beat_i, off = divmod(i, 2)
        ci = chord(tt)
        notes = chords[ci] + [chords[ci][1] + 12]
        if tt >= drop - 1e-6:
            if not off:
                m.add(m.music, tt, kick(), .85)
            m.add(m.music, tt, hat(open_=bool(off) and beat_i % 2 == 1), .19 if off else .1, pan=.3 if off else -.2)
            if not off and beat_i % 2 == 1:
                m.add(m.music, tt, clap(), .55, send=.25)
            m.add(m.music, tt, bass(note_hz(roots[ci] + (12 if (off and beat_i % 2) else 0)), int(BEAT / 2 * SR)), .5)
            for half in (0, 1):  # sixteenths after the drop
                ts = tt + half * BEAT / 4
                if ts < card:
                    k = (i * 2 + half) % len(notes)
                    m.add(m.music, ts, pluck(note_hz(notes[k] + 12), bright=4200), .13, pan=.35 * np.sin(i * .9), send=.3)
        else:  # the hook: half-time beat, closed hats, eighth plucks (audible at once, the drop still opens it up)
            if not off and (i // 2) % 2 == 0:
                m.add(m.music, tt, kick(), .6)
            m.add(m.music, tt, hat(), .11 if off else .06, pan=.3 if off else -.2)
            m.add(m.music, tt, pluck(note_hz(notes[i % len(notes)] + 12), bright=2600), .11, pan=.3 * np.sin(i * .9), send=.35)

    # into the drop: a reversed-cymbal swell when the hook is long enough, then a crash on the drop itself
    if drop >= 1.0:
        n = int(min(1.0, drop) * SR)
        m.add(m.music, drop - n / SR, hp(rng.standard_normal(n), 4000) * (t_(n) / (n / SR)) ** 3, .22, send=.4)
    if drop < card:
        n = int(1.6 * SR)
        crash = hp(rng.standard_normal(n), 5000) * np.exp(-t_(n) * 2.6)
        m.add(m.music, drop, np.stack([crash, np.roll(crash, 240)], 1), .2, send=.3)

    # end card: outro chord (A minor add9, transposed) + bass + bell arpeggio
    if card < dur:
        tail = dur - card
        m.add(m.music, card, pad([note_hz(n + up) for n in (45, 57, 60, 64, 71, 76)], int(tail * SR), 2200), .2, send=.5)
        m.add(m.music, card, bass(note_hz(33 + up), int(min(2.5, tail) * SR)), .6)
        for j, n in enumerate([69, 72, 76, 79, 81, 76]):
            m.add(m.music, card + .2 + j * BEAT / 2, bell(note_hz(n + 12 + up)), .11, pan=-.4 + .16 * j, send=.5)

    for t0, kind, g in cues:
        if kind == "whoosh":
            m.add(m.sfx, t0 - .22, np.stack([whoosh(.55), whoosh(.55)], 1) * [[.8, 1.0]], .5 * g, send=.25)
        elif kind == "tick":
            m.add(m.sfx, t0, tick(), .3 * g, pan=-.2, send=.15)
        elif kind == "lift":
            m.add(m.sfx, t0, whoosh(.5, 200, 2500, rise=True), .38 * g, send=.3)
        elif kind == "pop":
            m.add(m.sfx, t0, pop(500, 160, .2), .4 * g, send=.2)
        elif kind == "impact":
            m.add(m.sfx, t0, impact(), .7 * g, send=.4)
            m.add(m.sfx, t0 - .3, whoosh(.32, 800, 6000), .3 * g, pan=.3, send=.2)
        elif kind == "riser":
            length = min(1.2, t0)
            if length > .2:
                m.add(m.sfx, t0 - length, riser(length + .05), 1.0 * g, send=.4)
        elif kind == "chime":
            m.add(m.sfx, t0, bell(note_hz(93 + up)), .28 * g, send=.6)
            m.add(m.sfx, t0 + .02, bell(note_hz(100 + up)), .14 * g, send=.6)

    # mix: small reverb, music ducked under the kicks, gentle master
    ir_n = int(1.8 * SR)
    ir = rng.standard_normal((ir_n, 2)) * np.exp(-t_(ir_n) * 3.4)[:, None]
    ir = np.stack([lp(ir[:, 0], 6000), lp(ir[:, 1], 6000)], 1) * .03
    wet = np.stack([fftconvolve(m.send[:, k], ir[:, k])[:m.N] for k in range(2)], 1)
    duck = np.ones(m.N)
    for i in range(int((card - drop) / BEAT) + 1):
        a = int((drop + i * BEAT) * SR)
        if 0 <= a < m.N:
            n = min(int(.25 * SR), m.N - a)
            duck[a:a + n] *= 1 - .35 * np.exp(-t_(n) * 14)
    mix = m.music * duck[:, None] * .9 + m.sfx + wet
    mix = np.stack([hp(mix[:, k], 35) for k in range(2)], 1)
    # balanced for phone speakers: about -4 dB under 90 Hz (they can't play it, yet it eats the loudness budget)
    # and +2.5 dB of presence around 1.5-5 kHz
    low = np.stack([lp(mix[:, k], 90) for k in range(2)], 1)
    presence = np.stack([bp(mix[:, k], 1500, 5000) for k in range(2)], 1)
    mix = mix - .37 * low + .33 * presence
    mix = np.tanh(mix * 1.4) / 1.4
    fade = np.ones(m.N)
    fi, fo = int(.02 * SR), min(int(.9 * SR), m.N // 3)
    fade[:fi] = np.linspace(0, 1, fi)
    fade[-fo:] = np.linspace(1, 0, fo) ** 1.5
    mix *= fade[:, None]
    mix *= .89 / max(1e-9, np.max(np.abs(mix)))
    return mix, dur, cues, drop, card, up


def loudnorm_mux(video, wav, out):
    """two-pass loudnorm to -14 LUFS (peaks under -2 dBTP), muxed with the untouched video stream."""
    target = "I=-14:TP=-2:LRA=11"  # -2 dBTP: AAC (ours, then Instagram's) adds peak overshoot
    p = subprocess.run(["ffmpeg", "-hide_banner", "-i", wav, "-af", f"loudnorm={target}:print_format=json",
                        "-f", "null", "-"], capture_output=True, text=True)
    meas = json.loads(p.stderr[p.stderr.rindex("{"):p.stderr.rindex("}") + 1])
    af = (f"loudnorm={target}:measured_I={meas['input_i']}:measured_TP={meas['input_tp']}:"
          f"measured_LRA={meas['input_lra']}:measured_thresh={meas['input_thresh']}:offset={meas['target_offset']}:linear=true")
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", video, "-i", wav, "-map", "0:v:0", "-map", "1:a:0",
                    "-c:v", "copy", "-af", af, "-ar", str(SR), "-c:a", "aac", "-b:a", "192k", "-shortest",
                    "-movflags", "+faststart", out], check=True)
    return meas


def default_seed(board_path):
    """the kit's date as a day number, so reels posted on consecutive days get different keys (7-day cycle)."""
    m = re.search(r"(\d{4})-(\d{2})-(\d{2})", board_path)
    if m:
        return datetime.date(*map(int, m.groups())).toordinal()
    return zlib.crc32(board_path.replace("\\", "/").encode())


def main():
    board_path = sys.argv[1]
    seed = int(sys.argv[sys.argv.index("--seed") + 1]) if "--seed" in sys.argv else default_seed(board_path)
    board = json.load(open(board_path, encoding="utf-8"))
    video = os.path.join(os.path.dirname(board_path), board.get("out", "reel.mp4"))
    out = os.path.splitext(video)[0] + "-sound.mp4"
    mix, dur, cues, drop, card, up = score(board_path, seed)
    fd, wav = tempfile.mkstemp(suffix=".wav")
    os.close(fd)
    try:
        wavfile.write(wav, SR, (mix * 32767).astype(np.int16))
        meas = loudnorm_mux(video, wav, out)
    finally:
        os.remove(wav)
    print(f"{out}: {dur:.2f} s, transpose {up:+d}, beat drops at {drop:.2f} s, end card {card:.2f} s, "
          f"{len(cues)} effects, source {float(meas['input_i']):.1f} LUFS -> -14")


if __name__ == "__main__":
    main()
