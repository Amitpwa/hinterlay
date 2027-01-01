# Trend effects: what @enriquestories teaches, what Hinterlay lacks, and how to make it part of the app

Written 2027-01-02, rewritten the same day after a full read of the account (signed in as @hinterlay).
Source: Enrique Beli (@enriquestories, 1.4M followers, 926 posts). His Reels tab holds **366 reels**
(Nov 2025 to 1 Jan 2027); the older posts are photos and early reels.

**How this was analysed:** all 366 reel captions were read (295 are tutorials with a "Stack: step → step" and
"Tools: ..." line), view counts taken from the grid, and 8 of the most-viewed reels were watched frame by frame
(10 frames each): the 27.3M and 20.3M Story edits, the 14.4M WhatsApp recap, the 6.7M travel trend, the 7.2M wave
transition, the 5.3M colour switch, the 4.8M ghost and the 4.4M flying clothes. Category counts below are hand
tallies from the captions (approximate, ±5).

## 0. What the whole account says (the decision)

| What he posts | Reels (approx.) | Typical views | Tool he uses | Hinterlay today |
|---|---|---|---|---|
| **Story designs** (Instagram Story / WhatsApp status collages: photos in circles and polaroids, cut-out person popping out, music card, themed words) | ~100 | **all 10 most-viewed reels (7.7M to 27.3M)**, usually 1M+ | Instagram's own story editor | Missing: no story layouts, no photo-in-shape collage flow, no music card |
| Match-cut / "cover the lens" transitions (outfit, lighter, snap, kick, phone swipe) | ~55 | 100K to 2.6M | Edits, CapCut | Partly: cuts exist; nothing helps you *film* or *line up* the two clips |
| **Subject cut-out of a video clip on top of another** (ghost reacting, flying clothes, clone, pop out of phone, Spotify cover, coffee song) | ~35 | 0.4M to 4.8M | Edits "Remove background" | Missing as a layer (we segment every frame, but only to put text behind) |
| AI-generated videos (Higgsfield, Seedance, invideo, Runway, Luma, ElevenLabs; many paid ads) | ~35 | mostly 60K to 400K | cloud AI | Not planned (see "Not planned") |
| Text behind the subject, animated (travel trend, sunglasses text, text zoom, kicking text, spinning text, drink exposure) | ~15 | 0.4M to **6.7M** | CapCut: text → keyframes → duplicate → overlay → remove background | **Have it as the core feature**; missing one-tap trend motions |
| Masks, split screen, layouts (drink split, book turner, phone drip, talking head circle, grid, vibe layout, frame break) | ~15 | 0.1M to 1.3M | Edits mask | Missing: video layers, shape masks, layouts |
| Freeze, reverse, speed, wiggle, stop motion, colour switch | ~20 | 0.2M to 5.3M | Edits | Mostly have (freeze, reverse, speed, filters); missing boomerang/wiggle, speed ramp, stop motion from a burst, "switch at playhead" |
| Templates / recaps (clock recap, year recap, "new and old", music cover) | ~8 | 0.1M to 0.7M | CapCut templates, websites | Missing |
| Hand-drawn doodles on video (GRWM draw, drawing lines dance, drawing clothes, rainy window) | ~6 | 0.2M to 0.8M | CapCut draw, FlipaClip | Missing |
| Camera-only tricks (water drop macro, zoom-out) | ~4 | up to 3.7M | phone camera | Nothing to build (content ideas only) |

**Decision.** Three things give most of his reach, and all three fit what Hinterlay already does best (finding the
subject on the phone):

1. **Story Maker** (new): story and status designs from your photos, the subject popping out of the frame.
   His biggest format by far, and Studio + cut-outs are already the engine. Priority 1.
2. **Video cut-out layers + masks** (plan item B): one engine unlocks ~50 of his effects. Priority 2.
3. **Text-behind trend motions** (plan item C, first half): cheap, because the hard part is done. Priority 3,
   can ship before 2.

Then: Transform (A, code half done), a **transition camera** that helps film match cuts (D), layouts (E), recaps
(F), doodles and sound effects (G).

**Not a marketing gimmick:** every daily reel must be made end to end in Hinterlay with a feature that ships in
the app, and each feature below ships with a built-in *recipe* (the same one-tap starting point the reel shows), so
a viewer who installs can make exactly what they saw in under a minute.

### Most-viewed reels (for reference)

| Views | Date | Reel | What it is |
|---|---|---|---|
| 27.3M | 2025-06-08 | DKpfvHYNos- | Story: couple photos in overlapping circles, music sticker, polaroid |
| 20.3M | 2026-06-21 | DZ3AlACIIX5 | Story: beach photo, toggle-switch sticker "SUNDAY MOOD", handwritten line |
| 16.4M | 2026-04-24 | DXg_UWvjEXq | Story edit |
| 14.4M | 2026-08-12 | Db8boyyS-S4 | WhatsApp status summer recap (photo grid, polaroid frame, emoji), paid partnership |
| 12.7M | 2026-05-16 | DYZxNp-RtJc | Story edit |
| 10.9M | 2026-08-11 | Db6AOQrxCSj | Story: vacation |
| 9.9M | 2026-04-12 | DXCathfjM2V | Story edit |
| 7.7M | 2026-07-17 / 05-29 / 04-09 | Da5SoiDMCBV, DY7Uv7bRw9q, DW6H-URDBwg | Story: beach, food, ... |
| 7.2M | 2026-11-19 | Df7kFJDIENM | Wave transition (clip on top, opacity, brushed cut-out) |
| 6.7M / 5.5M | 2026-11-10 / 06-11 | DfkgKmgoLVs, DZc6dK2xQzo | Travel trend: giant word ("ITALY") behind the person, keyframed |
| 5.3M | 2026-04-08 | DW39szTDEal | Colour switch: black and white until a moment, then colour |
| 4.8M, 3.3M, 2.5M | 2026 | DXXBPAfDMBx, ... | Ghost reacting: see-through cut-out of yourself reacting |
| 4.4M, 4.2M | 2026-06-08 / 11-28 | DZVGfzDxBr1, DgSpRVdod3R | Walking outfit transition, flying clothes |

Story themes he repeats (good recipe list): beach, vacation, food, couples, besties, month themed (June, summer),
birthday, summer recap, Sunday mood.

## 1. Effects from the first pass (21), kept for detail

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

## 2. What to build

Ranked by reach (his views and how many effects it unlocks) × fit with Hinterlay ÷ effort. Every item is designed as
**Pick → tap → adjust**, never a tutorial.

### S. Story Maker: story and status designs from your photos, 2 sessions (NEW, priority 1)

His 10 biggest reels. Built on Studio (vector board: shapes, image fills, text, export) and the photo cut-out.
- Entry: radial menu **Story**, and "Make a story" on the photo export result. Canvas is 9:16 (1080x1920).
- **Pick 1 to 6 photos → pick a theme** (Beach, Vacation, Food, Couple, Besties, Birthday, Month, Recap, Sunday
  mood) → a finished design, then everything stays editable on the Studio board.
- Pieces the themes are made of (each also in an "Add" sheet):
  - **Photo in a shape:** circle, rounded box, heart, arch, polaroid, film strip, torn paper, stamp edge, phone frame.
    Tap to swap the photo, drag inside to move it, pinch to zoom inside.
  - **Pop out:** the subject's cut-out drawn again *over* the frame edge (head and hands break out of the circle or
    polaroid). One switch per framed photo. This is what his app can't do and ours does automatically.
  - **Music card** (drawn by us, any song name and artist the user types, progress bar, play icon; no Spotify or
    Apple logos or artwork), **toggle switch** ("SUNDAY MOOD ●"), **date / place stamp** (existing `Place`),
    **handwritten line** (script fonts), **emoji stickers**, **tape and paper scraps**.
  - Text behind the subject works inside the story too (the big word behind the person in one photo).
- **Animated story:** export as a still (PNG/JPG) or a 6-second MP4 where the pieces pop in one by one (reuses the
  video encoder). Share straight to Instagram Story / WhatsApp status (existing share intents).
- Model: a story is a Studio frame (`studio/StudioModel`), new node kinds only where needed (photo-in-shape = shape
  with image fill + `popOut` flag; music card and toggle = small vector groups from `studio/Starters.kt`).
- Privacy: board, thumbnails and typed words use `.privatePhoto()`.
- Acceptance: 3 photos → Couple theme → circles with a pop-out, music card, exported still and MP4 that match the
  board; shared to the Instagram story composer on the phone.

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

### C. One-tap trend recipes, 1 session (text half can ship before B)

Text half (needs nothing new, the travel trend alone had 12M views across two posts):
- **Big word behind** (travel trend): one word fills the frame behind the person and slowly grows.
- **Zoom through** (text zoom trend): the word rushes at the camera and the clip appears through a letter.
- **Rolling word** (dizzy spinning text): the word rolls around the person, in front on one side, behind on the
  other (front/behind switches with the angle).
- **Kick the text** (below).
- **Colour switch** (5.3M): black and white until the playhead, colour after, with a flash; one tap at the moment.
- **Wiggle / boomerang**: the selected part plays forward, backward, forward.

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

### D. Transition camera, match-cut helper and speed ramp, 1 to 2 sessions

His second-biggest category (~55 reels) is filmed, not edited. Help at the moment of filming:
- **Transition camera** (camera mode): record clip 1; the camera then shows clip 1's last frame at 40 % over the live
  view so the pose lines up; record clip 2; Hinterlay joins them where the lens was covered (darkest / blurriest
  frame) or at the loudest sound (snap, clap). Opens in the video editor.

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
- **Doodle layer** (GRWM draw, drawing clothes): draw on the preview; the lines draw themselves over time, with a
  pop sound. Plus a hand-drawn outline that follows the cut-out edge.
- **Sound effects** lane: pop, whoosh, click, camera shutter, record scratch (our own or CC0 recordings).
- **Cursor and emoji stickers** with a tap animation (outfit show-off, drink click).
- **Motion blur**, **Invert**, **Glow** in video effects.
- **Stop motion from photos**: pick a burst, each photo 0.1 to 0.2 s.

### Not planned

AI image / video generation (#21): needs a paid cloud model per video, against "everything on the phone". Revisit only
if on-device video models become practical.

## 3. Order and acceptance

1. **A Transform**: code written on branch `ashutosh/transform` (commit cc291d8), not tested yet; finish it first.
2. **C text half**: Big word behind, Zoom through, Rolling word, Colour switch, Wiggle.
3. **S Story Maker** (biggest reach).
4. **B Video layers + masks**, then the rest of **C** (Clone me, Vanish, Ghost, Talking head, Flying clothes).
5. **D Transition camera + speed ramp**, 6. **E Layouts**, 7. **F Recap templates** (before next December),
8. **G** any time.

For each: emulator-checked on a real portrait clip (text/pictures still behind the subject), export matches the
preview, and a 15-second demo reel recorded for the daily-reel session.

## 4. Marketing angle (store listing and daily reels)

Recreate the trend effects in Hinterlay and post them as "7 steps in other apps vs 1 tap here". Never use his videos,
name, face or audio; record our own footage. Credit a trend's originator ("Inspiration by …") only when copying a
specific creator's idea.

## 5. Daily posting (the same features, not separate marketing)

- Each week: 3 Story Maker posts (theme of the day), 2 text-behind trends, 1 video cut-out trend, 1 transition.
- Every post is recorded from the app (screen recording of the real flow + the final result), shows the tap count,
  and ends on the result. The recipe used is in the app under the same name.
- Format that works for him and fits us: 1 s result hook → hands/phone doing it → full result → "Save this".
- Never reuse his footage, audio, faces or captions; shoot our own photos and clips.

## Sources

- https://www.instagram.com/enriquestories/reels/ (all 366 reels, captions and views read 2027-01-02 while signed in)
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
