# Hinterlay showreel: storyboard (1:43.5, 80 BPM)

Two renders from one page: landscape 1920x1080 (`?o=l`) and portrait 1080x1920 (`?o=p`).

## Two clocks: story time and film time

The scenes are written in **story time**: one beat = 0.5 s, one bar = 2 s (the first cut's 120 BPM).
The film plays story time 1.5 times slower (`K = 2/3` in `src/core.js`), so every word and every
move stays on screen long enough to read: one beat = 0.75 s of film, one bar = 3 s. The film plays
three stretches of story in this order (`SEGS`):

| Story | Film | What |
|---|---|---|
| 0 to 32 s | 0:00 to 0:48 | hook, photo editor, video editor, camera |
| 100 to 112 s | 0:48 to 1:06 | stickers and the WhatsApp pack, 3D photo, depth clock (editor and live wallpaper) |
| 36 to 61 s | 1:06 to 1:43.5 | export, library, privacy, reach, payoff, montage, logo, end card |

The old bars 17-18 (story 32 to 36: stickers, 3D photo and depth clock in 4 s) are replaced by the
new chapter. The camera, the line, the finger and the title timing run on film time, in film order,
so they carry on across the joins. `seek(T)` takes film seconds; `storyAt(T)` / `filmOf(t)` convert.
Below, times are film time (m:ss) and `+` is the half beat after.

## The stage

A faint tunnel grid lies behind everything (the app's own `GridBackdrop`: 56 spokes, log-polar
rings so the cells stay square, about 8 % ink). It travels with the camera's zoom, so every push
and pull is felt across the frame, and its far rings, near the vanishing point, are softer and
fainter: a blur that deepens with depth. The title band is see-through, so the grid runs on behind
the words. While the phone is on screen it plays in a rounded window (inset 56 px in landscape,
48 px in portrait, radius 44, hairline edge) that grows out of the stage with the white wipe and
goes back with the black one, so a crop of the phone reads as a frame, never as a cut edge. The
window is an opaque pane carrying the same grid. Where the app itself is about tilting (3D photo,
depth clock) the pane leans in perspective (up to 6.5 degrees, in step with the clock's own
parallax: the side that turns away is the side its picture shifts from) and a blur that deepens
toward the far side follows the lean. All of it is in `src/frame.js`.

## The through-line object: the Edge

The logo is the product in miniature: a letter (H) standing **behind** a peak, split by one white
line, the ridge `M39,57 L49,67 L63,45`. That line is the cut-out edge, the border between a
subject and the words behind it. In the film it is one accent line (signal orange `#FF4D1C`, the
only colour besides black and white; also used on the key word **behind**). It never disappears.
It becomes, in order: an underline, a slash, a person's outline, the photo frame, the text caret,
the selected-font ring, a wipe edge, a curve path, a floor edge, a card ring, the timeline
playhead, a motion path, a transition edge, the effect ring, a voice waveform, the music bar,
the camera shutter ring, the photo's frame and the sticker's cut line, the pack button's ring, the
pack's progress bar, the WhatsApp button's ring, the 3D depth slider, the switch ring, the edge of
her hair where the clock goes behind it, the colour ring, the effect chip's ring, her hair again on
the wallpaper, the export chips and progress bar, the search underline, the phone's outline, a
strike-through, a horizon, the payoff outline, montage wipes, and finally the ridge of the logo.

Type: Geist only (the landing page face). UI: rebuilt from the app's real screens as HTML/SVG
layers with the app's Material icons. Photos with 3D letters are the app's own exports; all
cut-outs come from the app's ML Kit pass. No ads, no ad strips, no test-ad screens.
Titles sit on a quiet band (left in landscape, top in portrait); the phone slides under it.

## Beat by beat

| Bar | Time | Beats | Line becomes | On screen |
|---|---|---|---|---|
| 1 HOOK | 0:00 | b1 "Text" rises · + "on top" · b2 "looks" · + "flat." · b3 HIT the line lifts off the baseline and slashes the type · + it bends into a head and shoulders · b4 the outline closes in front of the words · + a woman fills the outline: the words are now behind her | underline → slash → her outline | black, huge white type |
| 2 BEHIND | 0:03 | b1 HIT hook words drop out · + "Put it" rises behind her · b2 "behind." (orange) · + push · b3 the line leaves her head and draws the photo frame · + the photo's studio fills from the frame inward · b4 HIT pull back: it is the canvas of the phone editor; the UI unfolds · + "BOSS MODE" rises behind her on the canvas | outline → photo frame | black → white |
| 3 TYPE | 0:06 | b1 HIT the frame line runs into the text field: caret · + cursor arrives · b2 tap · + B-O-S-S on 16ths · b3 M-O-D-E · + chip "Text" · b4 chip "Day & date stamps" · + chip "Caption ideas" | caret | "Type anything." |
| 4 FONTS | 0:09 | b1 HIT tap Font: typeface row unfolds · + Anton · b2 Bebas Neue · + Bangers · b3 Pacifico · + Monoton · b4 Press Start 2P · + Archivo Black (lands) | ring around the selected font | "30 fonts." + Outline · Shadow · Neon glow |
| 5 3D | 0:12 | b1 HIT tap Effects: 3D look tiles unfold · + the line stands at the canvas edge · b2 tap Gold balloon, wipe → GOLD · + ring moves · b3 Chrome → CHROME · + · b4 Ice → ICE · + Holo → HOLO (the app's real renders) | wipe edge | "3D letters." |
| 6 SHAPE | 0:15 | b1 HIT tap Shape, wipe to "RIDE OR DIE" · + Curved text on · b2 Arch · + Smile · b3 Wave · + drag a bend dot · b4 HIT wipe to "WORK FROM HAPPY" lying on the floor behind the laptop and dog · + settles | curve path → floor edge | "Bend it." / "Lay it down." |
| 7 INSPIRE | 0:18 | b1 HIT Inspire: cards unfold in masonry · + scroll · b2 scroll · + category chip · b3 tap "Main character" · + it opens on the canvas · b4 Ideas for your photo: MODEL MODE, HAPPY PLACE · + chip | card ring | "Ready-made looks." + Caption ideas |
| 8 TOOLS | 0:21 | b1 HIT tap Tools: 17-tool grid unfolds · + Crop · b2 Auto enhance · + Skin smoothing · b3 tap Looks: Vivid · + Noir · b4 Cinema · + Vintage (the app's colour matrices) | before/after edge | "A full photo editor." |
| 9 VIDEO | 0:24 | b1 HIT the line stands up: playhead; editor turns into the video editor, lanes unfold · + Music, Text, Stickers & pictures · b2 clips slide into Video lane · + text bar · b3 tap Play · + strip scrolls · b4 chip Speed · + chip Reverse | playhead | "Now it moves." + Trim & split · Speed · Reverse |
| 10 KEYS | 0:27 | b1 HIT the playhead bends into the motion path · + ◆ · b2 easing chips · + ◆ · b3 text travels the path, behind the subject · + ◆ · b4 tap Ease in-out · + | motion path | "Animate any word." |
| 11 TRANSITIONS | 0:30 | b1 HIT the line is the wipe between two clips · + tiles unfold · b2 Push · + · b3 Reveal · + · b4 Blinds · + | transition edge | "15 transitions." |
| 12-13 EFFECTS | 0:33 | 0:33 HIT picker unfolds · 0:33.75 Colour pop · 0:34.5 Spotlight · 0:35.25 Outline (the line traces the person, then turns white) · 0:36 HIT Retro group · 0:36.75 Old film · 0:37.1 Pixelate · 0:37.5 Frame group · 0:37.9 Mirror · 0:38.25 Kaleidoscope · 0:38.6 effect bar lands in its lane | ring on the selected effect | "23 video effects." |
| 14 VOICE | 0:39 | b1 HIT the line drops into the Voice lane as a noisy waveform · + Record · b2 the take grows · + · b3 Noise reduction: Smart, the noise between words flattens · + · b4 Studio · + | waveform | "Record a voice-over." + Noise reduction |
| 15 SOUND | 0:42 | b1 HIT the wave becomes the music bar · + chip Music · b2 Text to speech take · + chip · b3 .srt captions on the preview · + chip · b4 · + | music bar | "Music, speech, subtitles." |
| 16 CAMERA | 0:45 | b1 HIT the line closes into the shutter ring; camera viewfinder · + Original · b2 Vivid · + · b3 Noir · + · b4 Cinema · + shutter | shutter ring | "Live camera filters." |
| R1 STICKERS | 0:48 | HIT the Cartoon sticker sheet rises over the viewfinder · the ring becomes the photo's frame · tap Make it · the sticker draws in, the line travels to its cut line · Comic · Pop art · Pencil (the app's real sticker looks) · tap "Make a pack of 3 (Cartoon, Comic, Pop art)" | photo frame → sticker cut line → pack button ring | "Photo to sticker." + Cartoon, comic, pop art, pencil · People, pets and things |
| R2 PACK | 0:51.5 | HIT the sheet slides away: WhatsApp stickers · the three stickers land in the pack one by one (1 of 3, 2 of 3) · "Your pack is ready", 3/30 · "Add to WhatsApp" rises into place · tap | the pack's progress bar → the WhatsApp button's ring | "Straight to WhatsApp." + A pack of 3 in one tap · Add to WhatsApp |
| R3 3D PHOTO | 0:54 | HIT the 3D photo unfolds from the Depth slider · drag Depth to 100, the layers drift apart · tap Orbit · the window leans with the photo's motion | depth slider | "3D photos." + Photos that move in 3D · Save as video |
| R4 DEPTH CLOCK | 0:57 | HIT the editor in clock mode opens out of the Orbit chip: "9:41" behind her, the phone screen outlined, the rest shaded (2.3 screen guide) · "Behind the subject" off (the clock jumps in front of her hair) · on again · scroll · tap yellow · swipe the effects · tap Gradient | switch ring → her hair's edge → colour ring → effect chip ring | "Depth clock." + Time behind the subject · Fonts, colours, effects |
| R5 LIVE WALLPAPER | 1:01.5 | HIT "Frame your clock": the golden clock rises behind her · the planes shift with the tilt and the window leans with them, the far side softly blurred · tap "Lock & home" | her hair's edge | "A live wallpaper." + Tilt to see the depth · Lock screen and home |
| 19 EXPORT | 1:06 | b1 HIT export sheet · + 1080p · b2 4K · + 30 · b3 60 · + Export · b4 the line fills as the progress bar · + Ready to share | progress bar | "Up to 4K, 60 fps." (on supported phones) |
| 20 LIBRARY | 1:09 | b1 HIT Library, folders · + tap search · b2 t-r-i-p · + cards fold away, the rest reflow · b3 tap folder "Trips" · + · b4 · + | search underline | "Folders and search." |
| 21 PRIVATE | 1:12 | b1 HIT the line runs around the phone; pull back; stage goes black · + · b2 photo, video, voice icons stay inside · + · b3 chip No uploads · + · b4 chip On-device AI · + | phone outline | "Your photos never leave your phone." |
| 22 NO ACCOUNT | 1:15 | b1 HIT "Account" · + "Sign-up" · b2 the line strikes both out · + · b3 "Just open it." · + · b4 · + | strike-through | |
| 23 REACH | 1:18 | b1 HIT "178" counts up · + "countries" · b2 the line draws a horizon · + · b3 HIT "Free on Google Play." · + · b4 · + | horizon | |
| 24 RISER | 1:21 | b1 "Your words," · + the line draws a frame · b2 photo fills · + · b3 the line traces her outline · + · b4 push · + words drop | frame → outline | |
| 25 PAYOFF | 1:24 | b1 BIGGEST HIT "BEHIND" (orange) slams up behind her hair, wider than the frame · + "anything." · b2 layers drift (3D photo) · + · b3 · + · b4 the line peels off her · + | her outline | black |
| 26-27 MONTAGE | 1:27 | one look per beat, each wiped in by the line (across the frame in landscape, down/up it in portrait), each text fitted on one line as the app does: BOSS MODE · CAMPUS LIFE · PLOT TWIST · SOFT LIFE · SLOW MORNINGS · OUT OF OFFICE · DO NOT DISTURB · WORK FROM HAPPY; the white stage opens out of the line both ways | wipe edge | |
| 28 LOGO | 1:33 | b1 HIT the line folds into the ridge · + the H rises from behind it · b2 the peak fills below · + the tile grows · b3 "Hinterlay" · + · b4 "Put your words behind anything." · + | the ridge | white |
| 29-30 END | 1:36 | 1:36 HIT the line sweeps the QR in · 1:36.75 "Free on Google Play" · 1:37.5 "Scan to download" · 1:38.25 the line underlines "behind" · 1:39 "Made in love with Hinterlay. By Ashutosh Pandey." · to 1:43.5 the camera keeps pushing, the QR stays still and scannable | ridge | QR to the Play listing |

## Sound (written in code, Web Audio OfflineAudioContext)

80 BPM on the film's clock (the story's 120, slowed with the pictures), 35 bars. Kick on every
beat. A hit (sub drop + noise burst + metal tick) on every scene change marked HIT, the new
chapter's five included. Off-beat bass and claps once the phone is in, 16th hats in the video part,
a riser in the bar before the payoff, the biggest hit on 1:24, a bright chord when the logo forms,
and the groove thins out over the end card. Soft taps when the finger taps, and a tick for each
sticker landing in the pack.

## Rules kept

Springs with at most a small overshoot; nothing appears from nothing (it rises out of a mask,
unfolds, or is wiped in by the line); the camera always moves (each scene pushes 1.00 to 1.04
and starts from the zoom the last one ended on); outgoing and incoming text never overlap.
Not used: particles, glows, flares, camera shake, RGB split, crossfades, decorative gradients, bounce.

## Blur follows speed

Each film frame is the average of several renders spread over its 1/60 s: 3 as a rule, up to 24
where the camera zooms fast or the line bends quickly, so nothing moves more than about 3 px
between two of them (`window.subframes` in `src/late.js`). On top of that every moving part is
blurred along its own motion: the motion pass (`MO` in `src/core.js`) renders the moments just
before and after each frame, measures how far each part moved and blurs it that way, and softens
clip edges while they sweep; the camera blurs the world along its pan, and the line blurs along its
own travel. A few parts move by svg attribute, where the motion pass cannot see them: the hook photo
flies into the phone inside a box placed by `S()` (so the pass blurs it), the growing masks of the
figure and the studio blur their own sweeping edge (`maskSweep`), and the curved text and the logo
build report their speed (`subSpeed`), which buys enough renders that their bare edges step at most
1.5 px. The app's own video preview shows one picture per film frame, as a screen recording does,
so a jump of its playhead or a cut between clips never blends two pictures.
`render.mjs film` averages the renders itself and hands raw frames to ffmpeg.
