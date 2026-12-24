"""Original score + sound effects for the Hinterlay film, synthesised from scratch (no samples, no licences needed).

    python make_score.py cues.json out/score.wav

cues.json comes from `node render.mjs --page film.html?fmt=land --cues cues.json`: the same clock as the picture.
Music: 120 BPM, A minor (Am F C G), sections follow the film's scene starts. Effects: one synth per cue kind.
"""
import json
import sys

import numpy as np
from scipy.signal import fftconvolve, butter, sosfilt

SR = 44100
BPM = 120
BEAT = 60 / BPM
rng = np.random.default_rng(7)

cue_file, out_file = sys.argv[1], sys.argv[2]
spec = json.load(open(cue_file))
DUR = float(spec['dur'])
N = int(DUR * SR)
music = np.zeros((N, 2))
sfx = np.zeros((N, 2))
verb_send = np.zeros((N, 2))

# scene starts (must match film.html S)
S = dict(type=0, looks=3, device=7, video=10.5, fx=15, sticker=18.5, tilt=22, scale=24.5, hello=26.5)


def t_(n):
    return np.arange(n) / SR


def env_ad(n, a, d_pow=1.0):
    """attack seconds then exponential-ish decay to 0 over the rest."""
    e = np.ones(n)
    na = max(1, int(a * SR))
    e[:na] = np.linspace(0, 1, na)
    rest = n - na
    if rest > 0:
        e[na:] = np.linspace(1, 0, rest) ** (2.5 * d_pow)
    return e


def lp(x, hz, order=2):
    return sosfilt(butter(order, min(hz, SR / 2 - 100), 'low', fs=SR, output='sos'), x)


def hp(x, hz, order=2):
    return sosfilt(butter(order, hz, 'high', fs=SR, output='sos'), x)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, min(hi, SR / 2 - 100)], 'band', fs=SR, output='sos'), x)


def add(buf, at, sig, gain=1.0, pan=0.0, send=0.0):
    """mix a mono or stereo signal at time `at` (s); pan -1..1 equal power."""
    i = int(at * SR)
    if i >= N:
        return
    if sig.ndim == 1:
        a = (pan + 1) * np.pi / 4
        sig = np.stack([sig * np.cos(a), sig * np.sin(a)], 1)
    sig = sig[: N - i] * gain
    buf[i:i + len(sig)] += sig
    if send:
        verb_send[i:i + len(sig)] += sig * send


def note_hz(n):  # midi -> hz
    return 440.0 * 2 ** ((n - 69) / 12)


# ---------------- instruments ----------------
def saw(f, n, detune=0.0):
    t = t_(n)
    out = 0
    for d in (-detune, 0, detune):
        ph = (t * f * (1 + d)) % 1.0
        out = out + (2 * ph - 1)
    return out / 3


def kick(n=int(.42 * SR)):
    t = t_(n)
    f = 45 + 110 * np.exp(-t * 28)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t * 7.5) + 0.25 * np.exp(-t * 300) * rng.standard_normal(n)


def hat(n=int(.06 * SR), open_=False):
    if open_:
        n = int(.22 * SR)
    t = t_(n)
    return hp(rng.standard_normal(n), 7000) * np.exp(-t * (20 if open_ else 70))


def clap(n=int(.25 * SR)):
    t = t_(n)
    x = bp(rng.standard_normal(n), 900, 5000)
    e = np.exp(-t * 18)
    for k in (0.0, 0.011, 0.022):  # three quick hits
        e += 0.6 * np.exp(-np.clip(t - k, 0, None) * 120) * (t >= k)
    return x * e * 0.5


def pluck(f, n=int(.32 * SR), bright=3500):
    t = t_(n)
    x = saw(f, n, .003) + 0.5 * np.sin(2 * np.pi * f * 2 * t)
    return lp(x, bright) * np.exp(-t * 11)


def bass(f, n):
    t = t_(n)
    x = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * f * 2 * t + .3)
    e = np.minimum(1, t / .005) * np.exp(-t * 3.2)
    return np.tanh(1.6 * x) * e * 0.6


def pad(freqs, n, cut=1800):
    t = t_(n)
    x = sum(saw(f, n, .004) for f in freqs) / len(freqs)
    a = np.minimum(1, t / .6) * np.minimum(1, (n / SR - t) / .5)
    return lp(x, cut, 2) * a


def bell(f, n=int(2.4 * SR)):
    t = t_(n)
    parts = [(1, 1, 1.6), (2.76, .45, 2.6), (5.4, .25, 4), (8.9, .12, 6)]
    return sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * d) for r, a, d in parts) * np.minimum(1, t / .003) * 0.4


# ---------------- harmony ----------------
# Am  F  C  G  (bars of 2 s); voicings around A3..E5
CHORDS = [[57, 60, 64, 71], [53, 57, 60, 67], [48, 55, 60, 64], [55, 59, 62, 67]]
ROOTS = [45, 41, 36, 43]
bar_len = 4 * BEAT
nbars = int(np.ceil(DUR / bar_len))


def chord_at(t):
    return int(t // bar_len) % 4


# ---------------- arrangement ----------------
groove = (S['looks'], S['scale'])
for b in range(nbars):
    t0 = b * bar_len
    ci = chord_at(t0)
    if t0 >= DUR:
        break
    # pad every bar, slightly brighter in the groove, warm in the outro
    cut = 1200 if t0 < groove[0] else (2400 if t0 < groove[1] else 1600)
    if t0 >= S['hello'] - .01:
        continue  # the outro chord is placed by hand
    add(music, t0, pad([note_hz(n) for n in CHORDS[ci]], int(bar_len * SR) + int(.4 * SR), cut), .16 if t0 >= groove[0] else .12, send=.35)

for i in range(int(DUR / BEAT * 2)):  # eighth-note grid
    tt = i * BEAT / 2
    beat_i, off = divmod(i, 2)
    ci = chord_at(tt)
    in_groove = groove[0] <= tt < groove[1]
    if in_groove:
        if not off:
            add(music, tt, kick(), .9)
        add(music, tt, hat(open_=bool(off) and beat_i % 2 == 1), .14 if off else .07, pan=.3 if off else -.2)
        if tt >= S['device'] and not off and beat_i % 2 == 1:
            add(music, tt, clap(), .45, send=.25)
        # bass: root on the eighths, octave jump on the last eighth of each beat pair
        f = note_hz(ROOTS[ci] + (12 if (off and beat_i % 2) else 0))
        add(music, tt, bass(f, int(BEAT / 2 * SR)), .55)
    # arpeggio: 16ths from the video scene to the breakdown, eighths (quiet) in the intro
    if S['video'] <= tt < S['scale'] + 1.5 or tt < S['looks']:
        for half in (0, 1) if tt >= S['video'] else (0,):
            ts = tt + half * BEAT / 4
            notes = CHORDS[ci] + [CHORDS[ci][1] + 12]
            k = (i * 2 + half) % len(notes)
            bright = 2200 + 2600 * min(1, max(0, (ts - S['video']) / 10)) if ts >= S['video'] else 1600
            g = .11 if ts >= S['video'] else .06
            if ts >= S['scale']:
                g *= max(0, 1 - (ts - S['scale']) / 1.5)
            add(music, ts, pluck(note_hz(notes[k] + 12), bright=bright), g, pan=.35 * np.sin(i * .9), send=.3)

# breakdown swell + outro chord (Am add9) with bell arpeggio
add(music, S['scale'], pad([note_hz(n) for n in (57, 60, 64, 69, 71)], int(2.2 * SR), 900), .14, send=.5)
add(music, S['hello'], pad([note_hz(n) for n in (45, 57, 60, 64, 71, 76)], int((DUR - S['hello']) * SR), 2200), .2, send=.5)
add(music, S['hello'], bass(note_hz(33), int(2.5 * SR)), .6)
for j, n in enumerate([69, 72, 76, 79, 81, 76]):
    add(music, S['hello'] + .25 + j * BEAT / 2, bell(note_hz(n + 12)), .12, pan=-.4 + .16 * j, send=.5)

# ---------------- sound effects ----------------
def whoosh(dur=.5, lo=300, hi=3500, rise=False, n_=None):
    n = int(dur * SR)
    t = t_(n)
    x = rng.standard_normal(n)
    k = t / dur
    centre = lo * (hi / lo) ** (k if rise else np.sin(np.pi * k))
    # time-varying band: crossfade a few fixed bands (cheap and smooth)
    bands = np.geomspace(lo, hi, 6)
    out = np.zeros(n)
    for b in bands:
        w = np.exp(-(np.log(centre / b)) ** 2 / .35)
        out += bp(x, b / 1.4, b * 1.4) * w
    e = np.sin(np.pi * k) ** (1.5 if not rise else 3) if not rise else k ** 2.5
    return out * e * .5


def pop(f0=900, f1=280, dur=.09):
    n = int(dur * SR)
    t = t_(n)
    f = f1 + (f0 - f1) * np.exp(-t * 60)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 40) + .3 * np.exp(-t * 900) * rng.standard_normal(n)


def tick(f=3200, dur=.03):
    n = int(dur * SR)
    t = t_(n)
    return (np.sin(2 * np.pi * f * t) * .6 + .4 * hp(rng.standard_normal(n), 4000)) * np.exp(-t * 180)


def blip(f, dur=.12):
    n = int(dur * SR)
    t = t_(n)
    return (np.sin(2 * np.pi * f * t) + .3 * np.sin(2 * np.pi * f * 2 * t)) * np.exp(-t * 30) * np.minimum(1, t / .002)


def impact():
    n = int(1.4 * SR)
    t = t_(n)
    f = 38 + 60 * np.exp(-t * 9)
    boom = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 3.2)
    crack = lp(rng.standard_normal(n), 2500) * np.exp(-t * 14) * .4
    return boom + crack


def riser(dur):
    n = int(dur * SR)
    t = t_(n)
    k = t / dur
    f = 220 * 2 ** (2.5 * k)
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR) * .25
    noise = hp(rng.standard_normal(n), 2000) * .35
    return (tone + noise) * k ** 2


fx_scale = [76, 79, 81, 84, 86, 88, 91, 93, 96]  # rising pentatonic for the effect ticks
fx_i = 0
sticker_i = 0
for c in spec['cues']:
    t0, kind, g = c['t'], c['kind'], c['gain']
    if kind == 'whoosh':
        add(sfx, max(0, t0 - .22), np.stack([whoosh(.55), whoosh(.55)], 1) * [[.8, 1.0]], .55 * g, send=.25)
    elif kind == 'swoosh':
        add(sfx, max(0, t0 - .1), whoosh(.32, 800, 6000), .35 * g, pan=.4, send=.2)
    elif kind == 'whooshup':
        add(sfx, t0, whoosh(.45, 400, 7000, rise=True), .5 * g, send=.3)
    elif kind == 'pop':
        add(sfx, t0, pop(), .45 * g, send=.2)
    elif kind == 'tick':
        add(sfx, t0, tick(), .35 * g, pan=-.2, send=.15)
    elif kind == 'type':
        add(sfx, t0, lp(tick(2200, .02), 5000), .3 * g, pan=rng.uniform(-.4, .4))
    elif kind == 'fxtick':
        add(sfx, t0, blip(note_hz(fx_scale[fx_i % len(fx_scale)]), .1), .16 * g, pan=-.5 + .12 * fx_i, send=.3)
        add(sfx, t0, tick(4200, .02), .18 * g)
        fx_i += 1
    elif kind == 'impact':
        add(sfx, t0, impact(), .7 * g, send=.4)
    elif kind == 'scan':
        n = int(1.0 * SR)
        t = t_(n)
        f = 500 * 2 ** (2 * t)
        sweep = np.sin(2 * np.pi * np.cumsum(f) / SR) * (0.5 + .5 * np.sin(2 * np.pi * 22 * t)) * np.sin(np.pi * t)
        add(sfx, t0, sweep, .1 * g, pan=0, send=.5)
        add(sfx, t0, whoosh(1.0, 1500, 9000), .2 * g, send=.3)
    elif kind == 'lift':
        add(sfx, t0, whoosh(.5, 200, 2500, rise=True), .4 * g, send=.3)
        add(sfx, t0 + .4, pop(500, 160, .2), .35 * g)
    elif kind == 'key':
        add(sfx, t0, blip(note_hz([81, 84, 88][min(2, int((t0 - S['video'] - .7) / .7 + .01))]), .18), .2 * g, send=.4)
    elif kind == 'spot':
        add(sfx, t0, lp(impact(), 600)[: int(.6 * SR)], .45 * g, send=.3)
    elif kind == 'sparkle':
        for j in range(14):
            add(sfx, t0 + j * .07 + rng.uniform(0, .03), blip(rng.uniform(2200, 5200), .25) * .5, .1 * g, pan=rng.uniform(-.8, .8), send=.6)
    elif kind == 'sticker':
        add(sfx, t0, pop(1100 + 300 * (sticker_i % 3), 320, .08), .32 * g, pan=-.6 + .15 * sticker_i, send=.2)
        sticker_i += 1
    elif kind == 'tilt':
        add(sfx, t0, whoosh(.9, 250, 1800), .3 * g, pan=-.5 if g == 1 else .5, send=.4)
    elif kind == 'swell':
        n = int(1.2 * SR)
        add(sfx, t0, hp(rng.standard_normal(n), 3000) * (t_(n) / 1.2) ** 3, .18 * g, send=.4)
    elif kind == 'roll':
        for j in range(12):
            add(sfx, t0 + j * .055 * (1 + j * .06), tick(2600 + j * 120, .02), .16 * g)
    elif kind == 'riser':
        add(sfx, t0, riser(S['hello'] - t0 + .05), 1.1 * g, send=.4)
    elif kind == 'qr':
        for j in range(8):
            add(sfx, t0 + j * .075, blip(note_hz(84 + 2 * j), .06), .1 * g, pan=-.3 + .08 * j, send=.2)
    elif kind == 'chime':
        add(sfx, t0, bell(note_hz(93)), .3 * g, send=.6)
        add(sfx, t0 + .02, bell(note_hz(100)), .15 * g, send=.6)

# ---------------- mix ----------------
# simple reverb: exponentially decaying stereo noise impulse
ir_n = int(1.8 * SR)
ir_t = t_(ir_n)
ir = rng.standard_normal((ir_n, 2)) * np.exp(-ir_t * 3.4)[:, None]
ir = np.stack([lp(ir[:, 0], 6000), lp(ir[:, 1], 6000)], 1) * .03
wet = np.stack([fftconvolve(verb_send[:, k], ir[:, k])[:N] for k in range(2)], 1)

# duck music under kicks (sidechain feel) and under impacts
duck = np.ones(N)
for i in range(int(DUR / BEAT)):
    tt = i * BEAT
    if groove[0] <= tt < groove[1]:
        a = int(tt * SR)
        n = min(int(.25 * SR), N - a)
        duck[a:a + n] *= 1 - .35 * np.exp(-t_(n) * 14)
mix = music * duck[:, None] * 0.9 + sfx * 1.0 + wet
# gentle master: high-pass rumble, soft clip, fade in/out, normalise
mix = np.stack([hp(mix[:, k], 28) for k in range(2)], 1)
mix = np.tanh(mix * 1.4) / 1.4
fade = np.ones(N)
fi, fo = int(.02 * SR), int(.9 * SR)
fade[:fi] = np.linspace(0, 1, fi)
fade[-fo:] = np.linspace(1, 0, fo) ** 1.5
mix *= fade[:, None]
mix *= 0.89 / np.max(np.abs(mix))  # -1 dBFS peak
rms = np.sqrt(np.mean(mix ** 2))
print(f'peak -1.0 dBFS, rms {20 * np.log10(rms):.1f} dBFS, {len(spec["cues"])} cues')

from scipy.io import wavfile
wavfile.write(out_file, SR, (mix * 32767).astype(np.int16))
print('wrote', out_file)
