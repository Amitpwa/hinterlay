# Trend effects: what @enriquestories teaches, what Hinterlay lacks, and how to make it one tap

Written 2027-01-02. Source: the public posts of Enrique Beli (@enriquestories on Instagram, 1.4M followers; the same
tutorials on Threads @enriquestories and TikTok @enriquestory). Every post has the same shape: a short reel of a
trending effect, then a caption "Stack: step → step → step" and "Tools: your Phone, Edits / CapCut / FlipaClip".

**How complete this is:** Instagram and Threads show only a few posts without a login, so this list comes from the
posts that could be read (Instagram, Threads, TikTok and Pinterest copies: about 21 effects, mostly from the last
~6 months). Signing in to Instagram in the browser pane would let us read the whole grid and extend the list. The
videos were not watched frame by frame; the steps come from his captions.

## Why this matters

His audience is exactly ours: people who want a "how did they do that" effect on a phone. His tutorials need 4 to 8
manual steps in Edits or CapCut (duplicate, overlay, mask, keyframes, remove background, match cut). Hinterlay already
does the hardest step automatically (finding the subject on every frame), so most of these can become **one tap**:
pick the effect, pick the clip or photo, done, then adjust. The pitch: *his 7-step tutorial is one button in
Hinterlay*.

## 1. Every effect found, and where Hinterlay stands

| # | Effect (his name) | His steps (Stack) | His tools | Hinterlay today |
|---|---|---|---|---|
| 1 | Drawing Lines Dance | record → layers → pen & colour → draw a line on each frame | FlipaClip | Missing (only a still Outline effect) |
| 2 | Recap trend in clock style | collect pictures → template "Travel Vlog Clock" → upload | CapCut template | Missing (no templates) |
| 3 | Kicking Text trend | record → add text elements → keyframes | Edits | Partly: text, keyframes, behind the subject exist; no "hit" timing helper |
| 4 | Throwing Book trend | record clips → trim start/end → reverse | Edits | Have (trim, reverse) |
| 5 | Throwing Shoe transition | record 2 clips → cut when shoe hits foot → match cut (+ speed ramp) | Edits | Partly: cuts yes; no speed ramp, no match-cut helper |
| 6 | Year recap | pictures → website → customise → generate | a website | Missing (no automatic recap) |
| 7 | Phone selfie swipe transition | record → change outfit → record + selfies → trim → match cut | Edits | Partly: no match-cut helper |
| 8 | Talking head effect | record setting → hoodie → record → overlay → circle mask | CapCut | Missing: no video-on-video overlay, no shape masks |
| 9 | Drink split effect | record → freeze → delete part → overlay → mask | Edits | Partly: freeze yes; overlay + mask missing |
| 10 | Flying shirts show-off | record → overlay → remove background → keyframes | Edits | Partly: cut-out for photos/stickers, not for a video clip laid over another |
| 11 | Walking outfit transition, flying clothes | record → trim → overlay → remove background → keyframes → "Apparate" effect → repeat | Edits | Missing: video cut-out overlay, "vanish" effect |
| 12 | Vibe layout video | clips in a layout | Edits | Missing: split-screen layouts |
| 13 | Aesthetic Grid transition | clips → change format → add grid → duplicate → overlay → trim → mask → repeat | Edits | Missing: grid layouts |
| 14 | Mirror shake transition | record 2 clips → trim when phone shakes → match cut | Edits | Partly: Shake effect exists; no match-cut helper |
| 15 | Mirror slow-motion transition | record → trim → reverse → slow down | Edits | Have (reverse, speed); slow motion repeats frames, not smooth |
| 16 | Sunglasses text animation | record → text → keyframes → duplicate → overlay → mask & remove background | CapCut | **Have, automatically**: text behind the subject needs no duplicate/mask |
| 17 | Phone drop effect | record → overlay → duplicate → cut out → trim → keyframes → minimise | Edits | Missing: a video clip's cut-out as its own layer |
| 18 | Doorframe outfit transition | record clips → trim → reverse | CapCut | Have |
| 19 | Fashion / fan fashion transitions | record outfits → match cuts on a beat | Edits | Partly: no beat markers, no match-cut helper |
| 20 | Negative colour with a moving mask | record → duplicate → mask → keyframes → "Negative Color" → text | CapCut | Missing: invert effect, masks |
| 21 | Selfie morph / trendy eye effect | screenshots → AI image → AI video | Higgsfield AI | Missing, out of scope (cloud AI video, cost) |
| + | Instagram Story edits (white box, reveal sticker, couple story) | inside Instagram | Instagram | Instagram-only stickers; our photo editor covers the design part |

**Owner's request from the same review:** stretch a photo and change its perspective after putting it on the canvas.
Today: pictures in the photo editor have Size / Rotation / Opacity and perspective *presets* (Shape tab); pictures in
the video editor have a 4-dot perspective on the preview. **Missing:** free stretch (width and height separately),
corner dots on the *photo* canvas, skew, doing any of this to the main photo or clip itself, and the trending
"pixel stretch" look.

## 2. What to build, easiest to use first

Ranked by reach (how many of his effects it unlocks) × fit with Hinterlay ÷ effort. Every item is designed as
**Pick → tap → adjust**, never a tutorial.

### A. Transform: stretch, skew and perspective everywhere (owner's request), 1 session

- One **Transform** panel for any picture, sticker, design or text, and also for the main photo / video clip.
- On the canvas: **corner dots** = perspective, **side bars** = stretch one way, **centre** = move, plus the existing
  rotate. A loupe (zoomed circle under the finger) while dragging a dot, so corners land exactly.
- Panel: Stretch width, Stretch height, Skew, Tilt back, Turn, plus one-tap **Place on**: Floor, Wall left,
  Wall right, Billboard, Phone screen, Poster. "Keep shape" switch (locks the aspect).
- **Fit to a surface:** tap "Fit to…", then tap the 4 corners of a window, screen or poster in the photo; the picture
  snaps into that shape. (Later: suggest the corners from straight edges.)
- **Pixel stretch** (trend look): drag a line across the photo; everything past it repeats that one row of pixels,
  with the subject kept sharp in front. One slider: Length.
- Model: `TextLayer.perspective` already holds 4 corners; storing the quad covers stretch, skew and perspective.
  Video: `VideoText` uses the same quad and it can be keyframed, so a picture can *slide onto* a wall.

### B. Video layers: a clip on top of a clip, with shape masks, 1 to 2 sessions

Unlocks #8, #9, #10, #11, #13, #17, #20.
- "Add video on top" in the Picture lane: the second clip plays over the first (picture-in-picture), movable,
  pinchable, with keyframes and in/out motion like stickers.
- **Mask** chips: None / Circle / Rounded box / Half (left, right, top, bottom) / **Subject only** (our cut-out on every
  frame). Feather slider. The mask can be keyframed (drag it on the preview).
- Subject only is the big one: "flying clothes", "phone drop", "clone" and "drink split" become: add the clip on
  top → Subject only → done.

### C. One-tap trend recipes, 1 session after B

A **Trends** shelf in the video editor ("Make this") that builds the stack for the user, each with a 5-second
preview loop:
- **Clone me** (#9, #17): freeze the subject every N seconds and leave copies behind.
- **Kick the text** (#3): the text sits behind the subject, then at the playhead it flies away with a hit, shake and
  flash; the user only drags the playhead to the kick.
- **Vanish** (#11 "Apparate"): the subject fades out in particles / a flash at the playhead.
- **Talking head bubble** (#8): second clip in a circle, corner position, soft pop in.
- **Reverse throw** (#4, #18): takes the last second, reverses it, adds a whoosh.
- **Outfit switch** (#7, #14, #19): two clips, automatic match cut at the clap or shake (loudest sound peak or
  biggest motion), optional flash.
Each recipe is a preset over features that exist (or arrive in A/B), so it is small once the base exists.

### D. Match-cut helper and speed ramp, 1 session

Unlocks #5, #7, #14, #19.
- **Onion skin:** while trimming the start of clip 2, show the last frame of clip 1 at 40 % on top, so poses line up.
- **Cut on the moment:** suggest the cut at the loudest sound peak (clap, shoe hitting) or the fastest motion; one
  tap "Cut here on both clips".
- **Speed ramp** presets: Montage, Hero (slow in the middle), Bullet, Flash in/out, plus a simple 4-point curve.
  Sound follows with its pitch kept.
- **Smoother slow motion:** blend neighbouring frames now; optical flow later if needed.

### E. Layouts and grid, 1 session

Unlocks #12, #13. Add **Layout**: 2 side by side, 2 stacked, 3 columns, 2×2 grid, 1 big + 2 small; each cell takes a
clip or photo; tap a cell to swap. **Grid transition** preset: cells appear one by one, then the grid opens to full
screen.

### F. Recap templates, 1 to 2 sessions

Unlocks #2, #6 and the "year recap" trend every December and on birthdays.
- Pick 10 to 40 photos → choose a look: **Clock recap** (a clock dial spins between photos, date on the dial),
  **Film strip**, **Polaroid stack**, **Calendar flip**. Music cut to the beat automatically. The result opens in the
  video editor, fully editable. Photo dates only; never location without asking.
- Seasonal: show it on Home near 31 December (on-device only).

### G. Small additions (each under an hour)

- **Negative / invert** video effect (#20) and photo look.
- **Scribble outline** (#1): our Outline effect, but hand-drawn, wobbling and colour-cycling, drawn on every frame from
  the cut-out edge. FlipaClip's frame-by-frame drawing becomes one tap.
- **Beat markers** on the music lane so cuts snap to the beat.

### Not planned

AI image / video generation (#21): needs a paid cloud model per video, against "everything on the phone". Revisit only
if on-device video models become practical.

## 3. Order and acceptance

1. **A Transform** (owner's request, smallest, helps photos and videos).
2. **B Video layers + masks** (unlocks the most trends).
3. **C Trend recipes** (the "one tap" promise, and material for the daily reels).
4. **D Match cut + speed ramp**, 5. **E Layouts**, 6. **F Recap templates** (before next December), 7. **G** any time.

For each: emulator-checked on a real portrait clip (text/pictures still behind the subject), export matches the
preview, and a 15-second demo reel recorded for the daily-reel session.

## 4. Marketing angle (store listing and daily reels)

Recreate the trend effects in Hinterlay and post them as "7 steps in other apps vs 1 tap here". Never use his videos,
name, face or audio; record our own footage. Credit a trend's originator ("Inspiration by …") only when copying a
specific creator's idea.

## Sources

- https://www.instagram.com/enriquestories/ (profile; reels DhqUGPMIPzT, DhnpetoAO-3, DhlNUpPoDYJ)
- https://www.threads.com/@enriquestories
- https://www.threads.com/@enriquestories/post/DWg3T99iOXu/
- https://www.threads.com/@enriquestories/video/Dhibex2Emny/
- https://www.tiktok.com/@enriquestory
- https://www.tiktok.com/@enriquestory/video/7676872294337137953 (talking head)
- https://www.tiktok.com/@enriquestory/video/7657954361590484257 (grid transition)
- https://www.tiktok.com/@enriquestory/video/7625623688049642784 (flying clothes)
- https://www.tiktok.com/@enriquestory/video/7616783953155902752 (doorframe)
- https://de.pinterest.com/pin/529876712431150117/ (drink split)
- https://in.pinterest.com/pin/892768326159817737/ (vibe layout)
- https://in.pinterest.com/pin/118782508917891887/ (eye effect)
