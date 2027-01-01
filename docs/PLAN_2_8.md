# What to build after 2.7 (DRAFT, nothing locked)

Written 2026-12-31. Read-only look at Play Console, Firebase Analytics (3-30 Dec), reviews, crash reports,
the revenue log, the Play search page for "text behind photo", and the code.

**Method:** opportunity solution tree (start from the leak, not the feature), then RICE to rank
(reach x impact x confidence / effort). RICE inputs for impact, confidence and effort are judgement, not data.

## The numbers

| Step | Number | Source |
|---|---|---|
| Saw the app on Play | 1,940 devices | Play, 28 days |
| Opened the store page | 144 | Play |
| Tapped Install | 57 (40%) | Play |
| Device acquisitions / first opens / monthly active | 69 / 40 / 34 | Play |
| 7-day device retention | 2 (down 67%) | Play tile; read as 2 devices, not confirmed |
| Finished an export | 41 people, 85 exports | Analytics |
| Tapped Share | 8 people | Analytics |
| Removed the app | 30 people | Analytics |
| Allowed notifications | 5 people | Analytics |
| Purchases | 0 | Play |
| Ad earnings, 23-29 Dec | $0.18 | AdMob |

| Feature | People | Uses |
|---|---|---|
| Do magic: opened | 38 | 101 |
| Do magic: applied | 29 | 46 |
| Do magic: "More ideas" | 12 | 99 |
| Inspire look used | 26 | 47 |
| Curved text / perspective | 15 / 13 | 31 / 34 |
| Camera | 12 | 15 |
| Tilt wallpaper / depth clock set | 8 / 3 | 8 / 3 |
| Video exported | 6 | 22 |
| Sticker / erase / photo tools | 5 / 5 / 4 | 18 / 10 / 10 |

**How far to trust this**
- Analytics counts 112 first opens, Play counts 40. 27 of Analytics' 113 users are one model, IN2025 (OnePlus 8 Pro),
  barely engaged: probably Google's review devices. 7 more are "Moto G85 5G" (owner's phone or test emulator).
- So these numbers show direction only. A handful of people can flip any of them.
- Six written reviews, all 5 stars. Two contain a request: fewer/shorter ads before export (1.1), more video effects (2.1; 23 exist since 2.2).

## The leaks

1. **People don't come back.** The biggest leak.
2. **Few people share**: 8 of 41 exporters. Sharing is the free way to grow.
3. **Few people arrive**: 144 store visitors a month. No feature fixes this alone.
4. **We can't see where people get stuck**: `photo_selected` is only logged from Home; no event for the editor opening,
   subject not found, export started/failed/cancelled, or the video editor opening.

Not a leak: export itself, and the store page (40% tap Install).

## Before any feature

- **Editor crash** (Play, 2.5, Samsung A06): found and fixed 2026-12-31. Smooth on a photo of 960 px or less freed the photo while it was on screen.
- **Funnel events** for leak 4, and a filter for test devices.

## Ideas, scored

Reach = people a month, on about 40 real new users. Effort: 1 small, 2 medium, 4 large.

| # | Idea | Leak | Reach | Impact | Confidence | Effort | RICE |
|---|---|---|---|---|---|---|---|
| 1 | Finished designs right after picking a photo | 1 | 40 | 2 | 70% | 2 | 28 |
| 2 | Festival and occasion looks | 1, 2 | 40 | 1 | 50% | 1 | 20 |
| 3 | Hindi (Devanagari) fonts | 1 | 20 | 1 | 50% | 1 | 10 |
| 4 | Save my style, use it on another photo | 1 | 16 | 2 | 50% | 2 | 8 |
| 5 | Reveal video of a photo edit | 2, 3 | 16 | 2 | 50% | 2 | 8 |
| 6 | Change or remove the background, transparent PNG | 3 | 20 | 1 | 50% | 2 | 5 |
| 7 | App screens in Hindi, Spanish, Portuguese, Indonesian | 1 | 10 | 1 | 30% | 4 | 0.75 |
| 8 | Same style on many photos at once | 1 | 5 | 1 | 30% | 2 | 0.75 |
| 9 | More video effects | - | 3 | 0.5 | 50% | 1 | 0.75 |
| 10 | Automatic captions | - | 3 | 2 | 30% | 4 | 0.45 |

## The first six, challenged

**1. Finished designs right after picking a photo**
- Why: Do magic is the most used tool, but it is behind a button.
- Doubt: 99 "More ideas" taps from 12 people may mean they enjoy it, or that the ideas miss.
- Better version: ask "What should it say?" first (skippable) and put those words in the three designs. Today
  `Magic.suggest` only uses its own word lists. Keep "Start blank".
- Feasible: yes. `Magic.suggest`, `magicPreview` and `applyMagic` exist.
- Works if: more people export from their first photo; fewer "More ideas" taps per person.

**2. Festival and occasion looks**
- Why: 26 people used an Inspire look; most active users are in India. Republic Day is 26 January, then Valentine's Day and Holi.
- Doubt: only 5 people allowed notifications, so reminders reach almost no one. Put the looks first on Home instead.
- Feasible: yes. Built-in looks need a release; `ContentRepo` can also read them from Firebase, not tested live.
- Works if: looks used per person goes up in festival weeks.

**3. Hindi fonts**
- Why: the Hindi store page sells name art, but none of the bundled fonts contains Hindi letters. Hindi text falls back to
  the phone's plain font whatever style is picked.
- Doubt: no user has asked, and we don't log the script people type in.
- Better version: 5-6 free Google fonts, shown first when the text is Hindi. Check curved and 3D text with joined letters.
- Works if: exports with Hindi text appear (log the script only, never the words).

**4. Save my style, use it on another photo**
- Why: gives a reason to return. Exporters make about 2 exports each.
- Doubt: no direct request. Start with one button on the export result: "Same style, new photo".
- Feasible: yes. `HistoryStore` already saves and reads every layer.
- Works if: more people make a second export within 7 days.

**5. Reveal video of a photo edit**
- Why: a 3-5 s clip, plain photo -> words slide in behind the person, shows what the app does better than a still. The mark
  on it brings people back to the store.
- Doubt: sharing may be low because people save and post later, which we can't see.
- Feasible: yes. The 3D photo screen already separates the planes and exports MP4.
- Works if: shares per exporter go above 8 of 41, and store visitors rise.

**6. Change or remove the background**
- Why: a direct competitor (10K+ downloads) advertises background removal, and people search for it.
- Doubt: a crowded field; it could blur what Hinterlay is known for.
- Better version: only colour, blur, another photo, and transparent PNG. No AI-made backgrounds.
- Feasible: yes. The cut-out already exists in the editor.

## Not now

- **App translation:** all screen text is written in the code, none in string resources, so it is a big job. Do Hindi fonts first and see.
- **Captions, more video effects:** only 6 people exported a video. Captions also need a speech model; not researched.
- **AR video, more lock-screen clock work, more sticker styles:** very low use.

## Suggested order

1. **2.8**: crash fix, funnel events, idea 1, Republic Day looks.
2. **2.9**: "Same style, new photo", reveal video, Hindi fonts.
3. **Then stop and look.** At about 100 real new users, re-score. Drop anything that didn't move its "works if" line.

Alongside: more store visitors matter more than any feature here (showreel on YouTube and the listing, short clips).
