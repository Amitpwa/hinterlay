# Hinterlay 2.3 (versionCode 16): plan

Written 2026-12-23. Nothing here is built yet. The owner picks what goes in before any coding starts.

Starting point: 2.2 (vc15) and the store listing that now advertises the video editor were sent to Play review on 2026-12-21. **Checked in Play Console 2026-12-23 (read only):** Publishing overview says "Last published on December 22, 2026" with nothing waiting for review, and Production shows "Active, latest release 15 (2.2)", 178 countries. So both passed review. Play lists 3 recommendations for 15 (2.2): edge-to-edge may not show for all users, deprecated edge-to-edge APIs (known: from the Ads SDK and activity 1.13), and "improve memory and performance with R8 optimization". No crash, ANR or review data yet. 2.2 contains the 23 video effects, export settings (720p to 4K), text to speech, detach audio, SRT captions, cover, Library folders and search. The release APK is about 24 MB. Earlier releases kept it small by refusing big native libraries: face mesh (21.6 MB per ABI) and the selfie segmenter were both removed for that reason.

How the features were ranked: value to the user (what reel and story makers expect from a video editor, and what the listing already promises: "subtitles", "video effects"), then effort, then APK size. Every feature below adds **0 MB** of native code or models unless it says otherwise.

---

## Step 0: check what 2.2 never had checked (before any new code)

These shipped in 2.2 but the session notes list them as NOT checked. They are cheap to check, and finding a bug here is worth more than a new feature.

| Check | How | Who |
|---|---|---|
| 2K and 4K export on the phone (Moto G85) | Debug build on the phone with `adb install`; the owner exports one 2K and one 4K video from the editor (or the debug bench `--es hinterlay_bench_video <name>`, started over adb with the owner's OK). Read `VideoExport` log lines for GPU frames, time and errors. Large frames use 1 worker and 4 slots (`big` in `VideoExport`), never tried on real 4K. | Owner on the phone, Claude reads logcat |
| Pinch zoom on the timeline | adb cannot send two fingers, so only the phone can check it | Owner |
| Real mic recording: recording wave, voice clean-up levels by ear, speech boost | Owner records 10 s in a noisy room, exports with Off / Smart / Studio | Owner |
| Text to speech with the phone's real voices | Owner adds one TTS line, previews, exports | Owner |
| Cover picked from the phone's photos | Emulator: pick a cover photo, export, check frame 0 with ffprobe/frame grab | Claude, emulator |
| Export with the 13 newer effects (only Hearts was exported) | Emulator: one 720p export with one effect from each group; compare frames with the preview | Claude, emulator |
| Export time over a long effect range | Emulator: 59 s draft, one effect over the whole length; compare with no effect (effects force the CPU path) | Claude, emulator |

Expected size of this step: half a day. Any bug found is fixed before the features below.

### Step 0 results (2026-12-23, emulator, debug build of 91bc899)

- **Export with the 13 newer effects: works.** Draft made by hand (59 s clip trimmed to 13.5 s, text "FX TEST" behind the subject the whole time, one effect per second at strength 0.8: Spotlight, Outline, Slow push-in, Light leak, Bokeh, Old film, Pixelate, Snow, Rain, Confetti, Sparkles, Mirror, Kaleidoscope). 720p 30 fps export: 405 frames in 25.2 s (62 ms/frame, 93 frames on the GPU = the gaps with no effect, 312 cut-outs reused, 0 made), h264 720x1280 + AAC, 13.5 s. A frame from the middle of each effect shows the effect clearly, and the text stays behind the subject under every one, including Spotlight, Outline, Old film and Pixelate. NOT compared frame by frame with the editor preview (the earlier session checked every preview tile).
- False alarm while checking: a second "Hinterlay" word (2-5 s) and a doubled corner mark in that export came from the test clip itself. `media/1000000148` is `Movies/Hinterlay/hinterlay_video_1797590844708.mp4`, an earlier bench export with that text burned in. Use a camera clip for future checks.
- **Export time over a long effect: measured.** Same 59 s clip, a text behind the subject 0-5 s, 720p 30 fps, 1770 frames each:

  | Effect over the whole clip | Time | Path | vs. no effect |
  |---|---|---|---|
  | None | 51.9 s (29 ms/frame) | 1770 on the GPU | - |
  | Film grain (frame effect) | 56.9 s (32 ms/frame) | all CPU | +10% |
  | Colour pop (subject effect, cut-out every frame) | 73.1 s (41 ms/frame) | all CPU, 1770 cut-outs reused | +41% |

  So a long effect costs 10 to 40% more export time on the emulator, not a multiple; no failures, no fallbacks. Subject effects cost the most because of drawing through the cut-out (the editor had stored all 1770 cut-outs first, which took about 70 s while preparing). Phone numbers not measured. One earlier run of the no-effect export took 31 minutes of wall time but only 105 s by the app's own clock: the emulator VM was frozen in between (the PC was idle), not an app problem; the clean re-run is the number above.
- **Cover from a phone photo: works.** 4 s draft, Cover > Pick a photo > a photo from the system picker: the app copies it to `files/video/media/cover_<id>.jpg` (972x2160, capped at 2160 px) and saves the path in the draft. 720p export: 120 frames, frame 0 is the photo (centre-cropped to fill 720x1280, with the corner mark), frames 1-119 are the video, 119 frames on the GPU (the cover frame is drawn the CPU way, as designed). NOT checked: Library thumbnail of that export, a landscape cover photo.
- Phone-only checks (2K/4K, pinch zoom, real mic, TTS voices): waiting for the owner.

---

## The candidates, ranked

| Rank | Feature | User value | Effort | APK size |
|---|---|---|---|---|
| 1 | Freeze frame | High, used all the time in reels | Small (about 1 day) | 0 |
| 2 | Auto captions from speech (on the device) | Very high: most reels are watched muted; the listing already says "subtitles" | Large (3 to 4 days), works only on phones that offer on-device speech recognition | 0 (uses Android's own recognizer) |
| 3 | 3D parallax photo clips (using the subject cut-out) | High "wow", and it is our own signature: text between the person and the background, in motion | Medium (2 days) | 0 |
| 4 | Keyframed effect strength (fade effects in and out) | Medium: effects start and stop hard today | Small to medium (1 to 1.5 days) | 0 |
| 5 | Video effects in the photo editor | Medium: photo users get Light leak, Old film, Bokeh, Snow, Hearts... | Medium (1.5 days) | 0 |

Not recommended for 2.3 (reasons at the end): split screen / picture-in-picture, video templates, batch export.

### 1. Freeze frame

**What the user sees.** With a video clip selected, the clip toolbar gets **Freeze**. The picture at the playhead holds still for 2 s (length chips 1 / 2 / 3 / 5 s), then the clip plays on. On the timeline it is a dashed photo clip ring, like other photo clips; it can be trimmed, moved, deleted and given a transition. Text and pictures over that time stay where they are on the timeline.

**How.** Split the clip at the playhead (the existing `splitAtPlayhead`), grab the full-size frame at that source time (FrameStream or `MediaMetadataRetriever`, as the cover does), save it as a JPEG in `filesDir/video/media/`, and insert a photo clip (`photo = true`, `motion = PhotoMotion.NONE`) between the two halves. No new model field: it is a photo clip, so drafts, export and the Library already handle it.

**Files.** `ui/video/VideoEditorViewModel.kt` (`freezeAtPlayhead`), `ui/video/VideoEditorScreen.kt` (toolbar button + length chips), maybe `video/VideoRender.kt` (frame grab helper shared with the cover).

**Risks.**
- `gpuPlan`: photo clips always take the CPU export path. Fine for a few seconds; no change to the GPU path.
- Text behind the subject over the frozen part needs a cut-out of the photo clip: check that `cutoutNeeds()` / ProxyStore and the export's per-frame segmentation handle photo clips (one cut-out is enough; it must not run 60 times for 2 s).
- Rotated (90/270) and HDR sources: the frame grab must come out upright and not washed out.
- Drafts: no new enum. Clip audio: a photo clip is silent, so the sound pauses during the freeze (what other editors do too).

**Emulator check.** Freeze at 3.0 s for 2 s on the sample clip with a text behind the subject across it; preview plays still then moves; 720p export: frames 3.0 to 5.0 s identical, text still behind the subject, sound resumes at 5.0 s; a rotated clip; reopen the draft.

### 2. Auto captions from speech

**What the user sees.** **Captions** tool gets **Auto captions** next to Import .srt. Pick the language (the phone's on-device languages), pick what to listen to (clip sound / voice-overs / both), a progress bar, then captions appear on the Text lane in short lines (about 1 to 3 s each, max ~32 characters), in front near the bottom, in a caption style that can be changed for all of them at once. Every caption is a normal text item: edit the words, move it, keyframe it. If the phone cannot do it, the button explains why instead of failing.

**How.** Android's own on-device recognizer, no model in the APK:
- `SpeechRecognizer.createOnDeviceSpeechRecognizer` (Android 12+) fed from our own mixed audio through `RecognizerIntent.EXTRA_AUDIO_SOURCE` (Android 13+; 16-bit mono PCM through a pipe), with `EXTRA_SEGMENTED_SESSION` for long audio and `EXTRA_REQUEST_WORD_TIMING` (Android 14+) for word times.
- Audio comes from `AudioMix` (the export mix, resampled to 16 kHz mono); "Smart" voice clean-up can run first for noisy clips.
- Where there are no word times (Android 13), lines are timed with the voice activity detector already in `VoiceEnhance` (speech stretches) and the words of each result spread over its stretch.
- Line splitting and the caption list go into a new `video/AutoCaptions.kt`; the result reuses the SRT import path (`video/Srt.kt` -> caption texts).

**Files.** new `video/AutoCaptions.kt`, `audio/AudioMix` (a 16 kHz mono stretch), `ui/video/VideoEditorScreen.kt` (Captions sheet), `VideoEditorViewModel.kt`, maybe a caption style preset in `VideoModel.kt` (optional field, safe for old drafts).

**Risks.**
- **Availability is the big one.** On-device recognition depends on the phone (Google's speech services and a downloaded language pack). Android 10 to 12 phones (minSdk is 29) get no auto captions. Must check `SpeechRecognizer.isOnDeviceRecognitionAvailable` and the supported languages first and say plainly when it is not there. The Moto G85 (Android 14) should support it; the emulator image may not.
- Quality: music under speech lowers accuracy; Hindi and other listing languages depend on language packs.
- A bundled model (Whisper tiny/base, Vosk) would work everywhere but adds 40 to 75 MB: **rejected** for size.
- Privacy: everything stays on the device (`createOnDeviceSpeechRecognizer` never uses the network); the privacy policy's microphone line does not cover this, so add a line ("speech in your videos is turned into captions on your phone; nothing is uploaded").
- `gpuPlan`: captions are normal in-front texts, so the GPU path is unchanged.

**Emulator check.** Make a clip with known words using our own text to speech (Voice > Text to speech, words known in advance), run Auto captions, compare the words and timing with the script. If the emulator has no on-device recognizer, the "not available" path is what gets checked there, and the real run is on the phone (owner).

### 3. 3D parallax photo clips

**What the user sees.** A photo clip's Motion panel gets **3D** next to Still / Zoom / Pan: the person and the background move apart slowly (like the 3D photo / Wobble feature), and any text set behind the subject sits between the two planes, so it moves at its own depth. Strength slider.

**How.** Reuse `render/Wobble.kt` (`Wobble.build` makes back / mid / front planes; `drawFrame` draws them at a motion value). The cut-out comes from `PictureImport` / `SubjectDetector` once per photo, the background hole is filled with `SubjectPlate`, both cached next to the photo in `filesDir/video/media/`. `VideoRenderer.drawClipPicture` draws the planes for `PhotoMotion.PARALLAX` and hands the front plane on as the subject mask, so text behind works without per-frame segmentation.

**Files.** `video/VideoModel.kt` (`PhotoMotion.PARALLAX`, appended last), `video/VideoRender.kt`, `render/Wobble.kt` (planes from a file, cached), `ui/video/OptionTiles.kt` (animated tile), `VideoEditorScreen.kt` Motion panel.

**Risks.**
- Drafts: `PhotoMotion` is saved by name and read with `enumOr(..., ZOOM_IN)`, so adding a value is safe for old drafts. Only append; never rename.
- `gpuPlan`: photo clips already take the CPU path; no change.
- Memory: three full-size planes per parallax clip (export at 4K = 3 x 33 MB). Keep planes at the output size and only for the clip being drawn.
- Photos with no person: fall back to Zoom in (and say so).

**Emulator check.** Portrait photo clip with 3D and a text behind the subject: preview shows the planes moving apart, text stays between them, 1080p export matches the preview, a photo with no person falls back, old draft with Zoom in still opens.

### 4. Keyframed effect strength

**What the user sees.** With an effect selected, the Strength slider gets the same ◆ key button as text, and two quick chips **Fade in** / **Fade out** (adds keys at the ends). The effect bar on the timeline shows the diamonds. Effects can now ease in instead of switching on hard.

**How.** `VideoFx` gets `strengthKeys: Animated?` (the `Animated` track from `video/Keyframes.kt`, times relative to the effect's start, so moving the bar moves its keys). `FxPainter` already takes a strength per draw; the renderer asks the track at each moment. Resizing the bar scales or clamps the keys.

**Files.** `video/VideoFx.kt`, `video/VideoStore.kt` (optional `strengthKeys` JSON, missing = constant), `ui/video/VideoEditorViewModel.kt`, `ui/video/VideoEditorScreen.kt`, `ui/video/VideoTimeline.kt` (diamonds on effect bars).

**Risks.** Drafts: optional field, old drafts load as today. `gpuPlan`: unchanged (any active effect already takes the CPU path). Subject effects at strength 0 still need the cut-out: unchanged.

**Emulator check.** VHS with Fade in over 1 s: preview frames at 0 / 0.5 / 1 s show rising strength; 720p export matches; moving and resizing the bar keeps the fade; reopen the draft.

### 5. Video effects in the photo editor

**What the user sees.** The photo editor's Tools grid gets **Effects**: the still-picture effects from the video editor (Light leak, Bokeh, Old film, Pixelate, Snow, Rain, Confetti, Sparkles, Hearts, Mirror, Kaleidoscope, Spotlight, Colour pop, Blur behind, Outline, Subject glow) as tiles drawn on the photo, with Strength and a "Shuffle" for the particle ones (new seed). Motion-only effects (Shake, Zoom pulse, Flash, Slow push-in) are left out.

**How.** `FxPainter` draws one frame at a fixed time; the subject effects use the photo editor's existing subject mask. Saved in `meta.json` as kind name + strength + seed.

**Files.** `video/VideoFx.kt` (a still entry point, seed), `render/Compositor.kt` or `render/PhotoFx.kt` (where in the pipeline: before text so text behind still works, or after for overlays), `ui/editor/PhotoTools.kt`, `editor/EditorViewModel.kt`, meta.json read/write.

**Risks.** Overlap with existing photo tools (Glitch, Grain, Frames already exist). Ordering with text behind the subject needs care. Saved by `FxKind` name: same rule, only add.

**Emulator check.** Each tile on the sample portrait, Hearts + text behind, export JPEG matches, reopen from Library.

---

## Not recommended for 2.3

- **Split screen / picture-in-picture**: a second video decoded at the same time as the main one, every frame. That is the same codec load that caused the 1080p export crash in 1.9 (`MediaCodec.flush` under load). It also needs a new overlay-clip lane, and those frames would leave the GPU path. Worth a release of its own, after a codec-budget design.
- **Video templates (Inspire for videos)**: mostly content work (licensed clips or photo-only templates, preview videos), and template videos would grow the APK unless downloaded, which needs Firebase. Better once more video features exist.
- **Batch export**: few users export many photos at once; low value for the effort.

---

## Recommendation

**Step 0 + Freeze frame + Auto captions + Keyframed effect strength.**

- Freeze frame is a small, safe win that reuses photo clips.
- Auto captions is the feature reel makers ask for most, and it backs the "subtitles" keyword already in the listing. It adds no size because it uses the phone's own recognizer. The cost is that it only works on phones that support it.
- Keyframed strength is small and makes all 23 effects look better.
- If auto captions feel too uncertain (device support), swap it for **3D parallax photo clips**, which works on every phone and is uniquely ours.

Rough total: 5 to 7 working days, including the checks. versionCode 16, versionName 2.3, release notes in the 5 listing languages, privacy policy line for captions if Auto captions is in.

## Owner's choice (2026-12-23)

The owner picked **all four**: Step 0 checks, then Freeze frame, Auto captions, Keyframed effect strength and 3D parallax photo clips. Video effects in the photo editor are not in 2.3. Build order: Step 0, Freeze frame, Keyframed strength, 3D parallax, Auto captions last (largest, device-dependent). Rough total 7 to 9 working days.

## Release checklist (same as 2.2)
- Debug builds: move `app/google-services.json` aside during the build, put it back after.
- Bundle: only real AdMob ids, versionCode 16, microphone and camera not required, release APK launches on the emulator.
- Owner drags the bundle into Play Console (over 10 MB); nothing is sent for review without the owner's yes.
