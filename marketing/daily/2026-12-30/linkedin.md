# 2 · LinkedIn: Wed 30 Dec 2026 · The slow step was a copy, not the AI

Status: DRAFT · the strategist reviews it at 07:45; post only the FINAL version.

- **Post: today, 8:30-10:00 IST.** This kit ran late (about 10:25), so that window has passed: post it once it's FINAL, or
  keep it for a free weekday morning. The text has no "today" or "yesterday" in it.
- Attach **`reel-linkedin.mp4`** as a native video.
- Reply to every comment in the first hour.

---

A 59-second video took about 4 minutes to export on my phone.
I assumed the AI was the slow part. It wasn't.

I build Hinterlay, an Android editor that puts text behind you in photos and videos. To do that in a video, the app has
to find the person in the frames where the text sits behind them. That sounded like the expensive step, so that is
where I started.

It helped, and so did moving the decoder and the encoder onto the phone's hardware. The same clip at 1080p came down
to 84 seconds.

Then I timed one frame, step by step:
→ decoding it: about 8 ms
→ copying the picture from the graphics chip back into memory: about 17 ms

Two thirds of the time went on a copy. The frame was already on the GPU. I was pulling it out, drawing on it, and
pushing it back in for the encoder.

So the export now tries to never take the frame out. The clip, its colour filter and the person's cut-out are drawn on
the GPU, straight onto the encoder's input.

Same phone, same clip:
→ 1080p: 84 s → 68 s
→ 720p: 61 s → 49 s

Two things I kept on purpose:
1. The old path is still there. A frame the GPU path can't handle goes the slow way inside the same export, and if the
   GPU fails, the whole export runs again the slow way. Slow beats broken.
2. I checked the two paths against each other. The pictures differ by less than 1 part in 255 on average.

One honest limit: that is one mid-range phone (a Moto G85) and one clip. Yours will differ.

What I'd pass on: time each step before you optimise the one that sounds expensive. The cost is often in moving data
between steps, not in the steps.

Hinterlay is free on Google Play:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

Where did you last find the time going somewhere you didn't expect?

#BuildInPublic #AndroidDev #OnDeviceAI

---

## Hashtags (3)

| Tag | Why |
|---|---|
| #BuildInPublic | real numbers, including what didn't help |
| #AndroidDev | MediaCodec, GL and readback are their daily work |
| #OnDeviceAI | the cut-out runs on the phone; the post is about what that costs |

## Notes for the owner

- **It's written in your voice, so check it reads true to you**, above all "I assumed the AI was the slow part": the
  notes show the order of the work, not what you expected at the time.
- Alternative hook: "My video export spent two thirds of every frame copying a picture it already had."
- The video shows the app's video editor putting a gold 2027 behind a person; the post is about how that export got
  faster. The line "To do that in a video..." links the two.
- An earlier draft (23 Dec, v1 kit) mentioned "about 4 minutes to 68 seconds" in one bullet. If that post went out,
  this one is the story behind that line; if it didn't, nothing clashes.
- No series number (D-006). Nothing describes the maker as one person (D-003).
- Fact check (all in CLAUDE.md, session notes of 2026-12-18, "video import/preview/export rework #2"):
  - "About 4 minutes" for the 59 s clip: your own 1080p run on the Moto G85 before the rework (about 7 fps).
  - "Find the person only in the frames where the text sits behind them": cut-outs only where needed, same day's notes.
  - Hardware decoder (`FrameStream`) and the encoder's GPU input surface; 720p 61 s and **1080p 84 s** after "export
    pass #2".
  - Per frame at 1080p: decode about 8 ms + GPU read-back about 17 ms, "which is now the floor". "Two thirds" is 17 of
    25 ms: my arithmetic on those two numbers; other small costs in the frame are not in it.
  - GPU export (`GpuCompose`): clip, colour matrix, vignette and the cut-out drawn on the encoder's surface; texts are
    still drawn by the Canvas code and uploaded as a layer (the post doesn't claim the text is drawn on the GPU).
  - 720p 61 → 49 s, 1080p 84 → 68 s: Moto G85, the 59 s clip. In that benchmark 89 frames still took the CPU path.
  - Fallbacks: frames with a transition, a reversed clip, HDR and so on take the CPU path in the same export; any GPU
    error reruns the whole export on the CPU.
  - "Less than 1 part in 255 on average": GPU against CPU export of the same draft, measured on the **emulator**, not
    the phone.
  - Not in the post on purpose: two decoder lanes were tried and were no faster on this phone; later versions added
    photo clips and effects that take the CPU path.
- Don't promise viewers an export time for their phone. If asked which phone: Moto G85.
- Video alt text: "A gold 2027 rises in behind a young woman flicking her hair, in the Hinterlay video editor. Then
  three steps: add a photo or clip, type 2027, go gold and make it big. End card: Hinterlay, the cut-out runs on the
  phone, free on Google Play."
