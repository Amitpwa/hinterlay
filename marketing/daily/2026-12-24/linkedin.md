# LinkedIn: 2026-12-24 · Build log #2 (pillar A, "The effect" in the video editor, with a little "Under the hood")

Post window: Thu 24 Dec, 8:30-10:00 IST. It's Christmas Eve, so LinkedIn traffic is lower; if you'd rather
hold this post until Mon 28 Dec at the same time, it still works as written (it has no date words).
Attach `reel.mp4` as a native video. Reply to every comment in the first hour.

---

Putting text behind a person in a photo is one cut-out.
In a video, it's 30 cut-outs every second, on a phone.

That's the problem I had to solve for Hinterlay's video editor.

The reel below is a real screen recording: add a photo, type MOVE, pick a font, make it bigger, press play.
The word sits behind her the whole time, and it all runs on the phone. No upload, no server.

The first version cut out the subject on every frame of every clip. Correct, and slow.

The fix wasn't a faster model. It was doing less work:
→ The editor works out where a word or sticker is actually behind the subject, and only cuts out those
  moments (plus a few frames around them).
→ In one test project that meant 51 cut-outs instead of 122.
→ Export then reuses the cut-outs the editor already made, instead of making them again.
→ On the emulator, a 7-second 720p export went from about 19 seconds to under 10.

The lesson I keep relearning as a solo builder: before you optimise the work, ask whether it needs doing at all.
The fastest frame is the one you never process.

Hinterlay is free on Google Play if you want to try it on your own clips:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

What's a "just don't do the work" fix you've shipped?

#BuildInPublic #AndroidDev #MachineLearning

---

## Notes for the owner

- Alternative hook: "My video editor got 2x faster by doing less work."
- Fact check (all in CLAUDE.md):
  - "30 cut-outs every second": export is 30 fps (`VideoExport`, 1.6 notes) and the photo/video cut-out is
    ML Kit subject segmentation on the phone. Strictly, export cuts out even frames and blends odd ones in
    between; "30 a second" is the frame rate the effect has to hold. Soften to "a cut-out for every frame" if
    you want it exact.
  - "51 instead of 122", "about 19 s -> under 10 s": 2026-12-18 notes, "Video import/export rework" (emulator,
    6.8 s project, 205 frames 720p in 8.7-9.8 s vs ~19 s before).
  - The reel: recorded on the emulator today from the debug build of 2.2 (same features as the Play build).
- Don't say "first app to do this": other editors have the effect too; our angle is on the phone, automatic, private.
- Video alt text: "Screen recording of the Hinterlay video editor: the word MOVE is typed, enlarged and plays behind a woman sitting by a bicycle."
