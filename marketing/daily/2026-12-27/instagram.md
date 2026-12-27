# 1 · Instagram: Sun 27 Dec 2026 · 6 font styles for 2027 (carousel)

Status: DRAFT · the strategist reviews it at 07:45; post only the FINAL version.

- **Post: today, 19:00-21:00 IST, as a carousel post** (not a reel; Sunday is carousel day, STRATEGY.md §7).
- Files: `carousel/01.jpg` to `carousel/08.jpg`, in that order (1080x1350, 4:5). Cover: slide 1, which also reads in the
  grid's 3:4 crop.
- Main keyword: **2027 font style**. Supporting: New Year photo editing. Track: global and India.
- Seasonal: New Year week (DECISIONS.md D-001).
- main was merged into `marketing-videos` today; the capture build's flag and guards are still there.

## Before you tap Share

1. Select the 8 slides in order and choose the **4:5** crop, so nothing is cut.
2. **Sound (optional):** something calm and bright from Instagram's library. Nothing has to hit a beat.
3. **Caption:** paste the block below (hashtags included).
4. **Alt text:** Advanced settings > Accessibility; one line per slide below.
5. Share, then post the pinned comment and the story.

## Caption (paste as is)

```
2027 font style ideas: 6 fonts that look good BEHIND you ✨

For your New Year photo editing, save the names:
1. Bebas Neue: tall and clean
2. Outfit: round and simple
3. Abril Fatface: magazine cover
4. Pacifico: soft, handwritten
5. Luckiest Guy: loud, for party photos
6. Monoton: neon-sign lines
(The cover is Anton.)

All of them are in Hinterlay: type 2027, open Font, pick one. The app finds you in the photo and puts the text behind you, on your phone. Nothing uploaded.

Save this for your New Year photo 🔖
Want your name behind you? Comment it with a font number 👇 I'll make a few in this week's reels.

Free Android app: link in bio.

#happynewyear2027 #newyear2027 #photoediting #androidapps #namebehindyou
```

## On-screen text (already on the slides)

| Slide | Picture | Text on screen |
|---|---|---|
| 1 | White 2027 (Anton) behind a woman with long hair | 6 font styles for 2027 · One from each font group in the app. Swipe → |
| 2 | Black 2027 behind a man on the grass with a coffee | 1. Bebas Neue · Bold · tall and clean, fills the frame |
| 3 | Black 2027 behind a woman with headphones and a dog | 2. Outfit · Modern · round and simple |
| 4 | White 2027 behind a woman on a green sofa | 3. Abril Fatface · Serif · the magazine cover look |
| 5 | Black 2027 behind a woman with a mug | 4. Pacifico · Script · soft, handwritten |
| 6 | Black 2027 behind a woman in a blue shirt | 5. Luckiest Guy · Fun · loud, for party photos |
| 7 | White line 2027 behind a woman by a bicycle | 6. Monoton · Retro · neon-sign lines |
| 8 | Black end card | SAVE THIS · for your New Year photo · Hinterlay · free Android app · Link in bio |

## Pinned comment

```
Which one is your 2027? Comment the number and your name 👇 I'll put a few behind someone in this week's reels.
```

## Story (1 minute, right after the post)

Share the post to your story with a **poll sticker**: "Your 2027 font?" with "Bebas Neue (bold)" / "Pacifico (script)".
No link sticker today (Wednesdays only, STRATEGY.md §9).

## Alt text (one per slide)

```
1. 2027 in a bold white font behind a woman with long brown hair. Text: 6 font styles for 2027.
2. 2027 in the Bebas Neue font behind a man sitting on grass.
3. 2027 in the Outfit font behind a woman wearing headphones.
4. 2027 in the Abril Fatface font behind a woman on a green sofa.
5. 2027 in the Pacifico font behind a woman holding a mug.
6. 2027 in the Luckiest Guy font behind a woman in a blue shirt.
7. 2027 in the Monoton font behind a woman sitting by a bicycle.
8. Save this for your New Year photo. Hinterlay, free Android app.
```

## Hashtags (5)

| Tag | Role | Why |
|---|---|---|
| #happynewyear2027 | keyword (seasonal) | "happy new year 2027 text" is suggested with "design" and "png" |
| #newyear2027 | keyword (seasonal) | the season's plain tag |
| #photoediting | broad | the category |
| #androidapps | audience | the fonts are in an Android app |
| #namebehindyou | series | our tag on every post |

Not used: #newyeardp (yesterday's post was the DP one), #nameart (back on 2 January), #viral / #fyp (say nothing), a font
tag (none in the pool yet; the strategist may want to add one). Hashtag sizes not checked.

## Comment plan (first hour: reply to every comment)

- **A name and a number:** "Done ✓ it's going into one of this week's reels", then copy the first name and the font into
  `marketing/private/inbox.md` (no handles).
- "Which app?" → "Hinterlay, free on Android, link in bio."
- "Can I use these fonts elsewhere?" → "They're Google Fonts, so you can find them by name."
- "Hindi fonts?" → "I need to check how Hindi names look before I promise anything. Which name?" (DECISIONS.md, open
  question: don't claim support.)
- "iPhone?" → "Android only for now."
- "Is it free?" → "Free with ads; there's an optional one-time purchase to remove them."
- Spam or abuse: hide it, don't argue.

## Alternate hook

Slide 1 title: **"Which 2027 is you?"** Caption first line: "Which 2027 font style is you? 1 to 6 👇". It asks for comments
instead of saves; change `title` in `carousel.json` and re-render.

## YouTube Shorts

Not today: a carousel has no video file.

## Fact check

- The six fonts and their groups (Bold, Modern, Serif, Script, Fun, Retro), and Anton: the app's own list,
  `editor/Model.kt` (`FontChoice`, `FontCategory`); the picker shows the groups as chips (`ui/components/FontPicker.kt`).
  The slides use the app's bundled font files.
- "They're Google Fonts": CLAUDE.md ("Google Fonts in `app/src/main/assets/fonts`").
- "Type 2027, open Font, pick one": the editor's Text and Font tabs (CLAUDE.md; yesterday's recording shows both).
- "Finds you in the photo and puts the text behind you, on your phone. Nothing uploaded": `store/listing.md`.
- "Free with ads, one-time purchase": `store/listing.md`.
- **What the slides are:** composed by `marketing/tools/make_carousel.py` from the app's template photos, cut-outs and
  fonts. They were **not made in the app**; don't say "made in Hinterlay".
- Footage: none, on purpose; a carousel doesn't need a recording. The emulator was idle. The capture app was not
  rebuilt after today's merge, so rebuild it before the next recording.
- Keywords: Google India autocomplete, 27 Dec, about 07:30 (`brief.md`). The scout's brief had not arrived after
  20 minutes, so the kit job wrote it.
- Names from comments: none, the inbox is empty. No photo credit line (D-004).
- Photos: soft and wfh are new to the kits; campus, boss, ride (23 Dec), chill and slow (25 Dec) are repeats inside
  7 days, because seven different people were needed.
