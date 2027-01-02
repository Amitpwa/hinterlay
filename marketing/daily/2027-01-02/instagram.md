# 1 · Instagram: Sat 2 Jan 2027 · Name on photo? Put it behind

Status: **FINAL** · reviewed by the strategist on 2 Jan 2027 (why: review.md). Post this version.

**Posted 2 Jan 2027, about 09:37 IST**, from the web: silent (no sound in this file), no alt text (the web has none for reels), pinned comment and story not done yet, and two hashtags swapped by size (#textbehindimage -> #nameediting, #photoediting -> #photoeditingapp): https://www.instagram.com/hinterlay/reel/DhreuvNskbF/ . To pin it to the top of the grid, use the phone app (the web has no pin).

- **Post: today, 19:00-21:00 IST, as a Reel.**
- File: `reel.mp4` (1080x1920, 30 fps, 13.2 s, silent, 3.6 MB; re-rendered by the strategist at 09:13). Cover: `cover.jpg` (remade).
- Main keyword: **name on photo**. Supporting: name behind photo, add name on photo. Track: both (India and global).
- Theme: Saturday, #NameBehindYou before/after (STRATEGY.md §7). New Year week is over: no 2027 wording, no seasonal tags.
- Track for the sound: calm, with one clear hit (see below).
- **What this reel is, and isn't (read before posting).** It is a rendering, not app footage: the kit could not use the
  emulator at 07:00 and the strategist could not at 09:10 either (another session was testing the main debug app in
  the video editor; that app shows test ads, so it is never recorded). The before and after pictures are drawn by our
  own renderer from a template photo, in the order the app draws (photo, name, person). The format, keyword, hook
  and ask are the brief's; the "real app export" hook (D-005) is not met today. Don't call the reel or its pictures
  "made in Hinterlay"; the caption doesn't.
- **Fixed in the final picture:** the cut-out carried a piece of the white cushion beside her face, which sat in front
  of the N and the Y and looked like the effect going wrong. A cleaned copy of the cut-out (`clean_fg.py` >
  `wfh_fg_clean.png`) is used in every scene now; the cover was remade from the new reel.
- **main was not merged by the kit today**, so the capture app on the emulator is still the 2.8 build of this morning.
  Nothing in this reel depends on it.
- **The inbox is empty**, so no commenter's name was used. ANANYA is a sample first name picked by the kit; the reel
  never says it came from the comments.
- Renderer change (kit): `make_reel.py`'s depth scene got a `"front": true` option (the word drawn ON the person, for
  the "before" half). `stills.py` in this folder makes `before_wfh.jpg` and `after_wfh.jpg` with it.

## Before you tap Share

1. **Sound:** a calm track from Instagram's own library, low volume, with one clear hit at **0:00.6**, where the name
   drops behind her. Other cuts: 3.0, 5.8 and 8.4 s; the second before/after cut is at 9.2 s; the end card starts at
   10.6 s.
2. **Cover:** Edit cover > add from camera roll > `cover.jpg`. The 3:4 grid crop keeps the hook line, the name and her
   face.
3. **Caption:** paste the block below (hashtags included).
4. **Alt text:** Advanced settings > Accessibility, if Instagram offers it for reels.
5. Share, then post the pinned comment and the story.

## Caption (paste as is)

```
Name on photo? Put your name BEHIND you, not on your face ✨

Same photo, same name, same size. The only change: the name sits behind her instead of on top.

How to add your name behind a photo: open the photo and type the name. The app finds you in the picture and tucks the name behind you. Then pick a font. No AI prompt, the cut-out runs on your phone.

Comment your name 👇 I'll make a few this week.
Know someone who writes their name across their photos? Send them this.

Free Android app: link in bio.

#namebehindyou #nameart #textbehindimage #photoediting #androidapps
```

First line: 58 characters, keyword first. The how-line now starts with the supporting phrase people type, "add name
behind photo" (D-008).

## On-screen text (already in the video)

| Time | Picture | Text on screen |
|---|---|---|
| 0.0-0.6 | Before: ANANYA in tall black letters ON the photo, across her forehead and eyes | Name on photo? |
| 0.6-3.0 | Cut: the same name, same size, BEHIND her head and headphones | Name on photo? Put it BEHIND. |
| 3.0-5.8 | The name rises in behind her in a serif font (DM Serif Display) | Type a name. The app finds you in the photo. |
| 5.8-8.4 | The name rises in behind her in a script font (Pacifico) | Any font. It goes behind you. |
| 8.4-9.2 | The first "before" again | Before |
| 9.2-10.6 | The "after" again | After |
| 10.6-13.2 | Black end card | YOUR NAME, BEHIND YOU · Send this to a friend who needs one · Hinterlay · free Android app · Link in bio |

The last picture before the card is the hook's "after", so the loop reads as one piece.

## Pinned comment (post it right after sharing, then pin it)

```
Whose name goes behind them next? Comment it 👇 I'll make a few this week. Free Android app, link in bio.
```

## Story (1 minute, right after the reel)

Share the reel to your story with a **poll sticker**: "Your name on a photo:" ("On top" / "Behind me"). No link
sticker today (Wednesday is link day).

## Alt text

```
Name on photo, before and after: a woman with curly hair and white headphones sits on the floor by a sofa. First the name ANANYA is written in big black letters across her face. Then the name is behind the photo's subject: the same letters sit behind her head. The name appears again behind her in a serif font and a script font. End card: your name, behind you, send this to a friend.
```

## Hashtags (5)

| Tag | Role | Why |
|---|---|---|
| #namebehindyou | series | our tag on every post |
| #nameart | keyword (India) | a name written big on a photo is what people call name art |
| #textbehindimage | keyword (global) | the effect's global search phrase; today's track is "both" |
| #photoediting | broad | a photo edit |
| #androidapps | audience | back in its slot now the seasonal tags are gone |

Not used: #nameediting (1 Jan's tag), #namedp (DP days), #happynewyear2027, #newyear2027 and #newyeardp (the season
ended on 1 Jan), #textbehindvideo / #videoediting / #reelsediting (video days), #viral / #fyp (say nothing). There is
no #nameonphoto tag in the pool; the keyword is in the first line, on screen and in the alt text instead. Hashtag
sizes not checked (Instagram search needs a login).

## Comment plan (first hour: reply to every comment)

- **Someone writes a name:** "Done ✓ it's going into one of the next reels", then copy the first name into
  `marketing/private/inbox.md` (no handles). The inbox is still empty, so these matter most.
- "Which app?" → "Hinterlay, free on Android, link in bio."
- "How do I put it behind?" → "Open a photo and type the name. The app finds the person and puts the text behind them
  by itself."
- "Can I keep it in front instead?" → "Yes, each text can sit behind or in front."
- "Which fonts are those?" → "Anton, DM Serif Display and Pacifico. All three are in the app."
- "Is it AI? Do I need a prompt?" → "No prompt. It finds the person right on your phone."
- "Does it work in Hindi?" → "I haven't tested Hindi names properly yet, so I won't promise. English letters work."
- "Is it free?" → "Free with ads; there's an optional one-time purchase to remove them."
- "Watermark?" → "Free exports carry a small 'Made with Hinterlay' mark in the corner. One purchase of any kind lets you
  turn it off."
- "iPhone?" → "Android only for now."
- Spam or abuse: hide it, don't argue.

## Alternate hook

**"Before: on you. After: behind you."** (the brief's second hook). In `reel.json`, set the first scene's
`before_caption` to "Before: on you" and its `caption` to "After: behind you", then re-render. Caption first line:
"Name on photo, before and after: on you vs BEHIND you".

## Also on YouTube Shorts (optional, same file)

Title (47 characters): `Name on Photo? Put Your Name BEHIND You Instead`

```
Add a name on a photo so it sits behind the person, not on top. Open your photo, type the name, pick a font:
Hinterlay finds you in the photo and puts the name behind you, right on your phone. No AI prompt needed.
Free on Google Play:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dyoutube
Comment your name for the next one.

#NameArt #TextBehindImage #NameBehindYou
```

## What differs from the brief (and why)

- **No real app footage and no app export** (see the top). The brief asked for both. The format, keyword, hook, photo,
  ask and hashtags are the brief's.
- **No "how" steps on screen.** Without a recording there are no steps to show, so the middle of the reel shows the
  name arriving behind her in two more fonts, and the caption carries the how. No step count is claimed anywhere.
- **Black letters, not white.** The room in `wfh` is almost white; black reads better and suits the brand.
- **One photo only.** `slow` was tried as a second person: her head sits at the right edge and hides the whole last
  letter of any name, so it was dropped.
- **Positioning line:** "No AI prompt, the cut-out runs on your phone" is in the caption, not on screen (the screen
  keeps to the hook, two short lines and Before / After).

## Fact check

- "Name on photo", "write names on pictures", "name art": `store/listing.md` (full description).
- "The app finds you in the photo and tucks the name behind you", "on your phone": `store/listing.md` ("It finds the
  subject right on your phone and slides your words behind it").
- "Open your photo and type the name": `store/listing.md`, "How to put text behind a photo", steps 1-2.
- "Pick a font", "any font": `store/listing.md` ("56 stylish fonts"); the three fonts shown (Anton, DM Serif Display,
  Pacifico) are files in `app/src/main/assets/fonts/`. A script font behind a person was drawn by the renderer today,
  not tried in the app today.
- "Each text can sit behind or in front" (comment reply): CLAUDE.md, notes of 2026-12-14 (layers: "behind/in front")
  and 2026-12-31 (a design's words "go in front" when the subject would hide them). Not tapped in the app today.
- "No AI prompt, the cut-out runs on your phone": allowed line in D-003.
- "Free with ads, one-time purchase", the corner mark and how it is turned off: `store/listing.md`; CLAUDE.md, notes of
  2026-12-19.
- "Same photo, same name, same size": true of the two pictures; both come from one script (`stills.py`) that changes
  only the drawing order.
- Hindi reply: DECISIONS.md, open questions (not checked in the app).
- **Footage and device:** none. The emulator (`emulator-5554`) was in use by another session; this kit took
  screenshots only and sent no taps. Never the owner's phone.
- **What the reel is:** rendered by `make_reel.py` from the template photo `wfh` and its cut-out
  (`app/src/main/assets/templates/`), with the renderer drawing the name between them, the same order the app draws
  in (photo, text, subject). **It is not app footage and not an app export.** Don't say "made in Hinterlay" about the
  reel or about the pictures in it. The caption doesn't.
- Keywords and hook: the scout's brief (Google and YouTube autocomplete, 2 Jan).
- Names from comments: none, the inbox is empty. ANANYA is a sample name. No photo credit line (D-004).
- Strategist, 2 Jan: eight frames of the final `reel.mp4`, the LinkedIn end card and the cover's 3:4 crop were looked
  at after the re-render; the N and the Y are whole now. The cleaned cut-out changes only the cushion beside her face.
- Not checked: the reel at full speed on a phone (frames were checked on the PC); how the chosen sound lines up with
  the cuts.

## Left on the emulator

Nothing. Neither the kit nor the strategist installed, recorded or tapped anything (the strategist took three
screenshots over adb and read the foreground app's name); the other session's app was left as it was.
