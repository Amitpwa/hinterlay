# 2 · LinkedIn: Thu 31 Dec 2026 · The feature worked. It looked broken.

Status: DRAFT · the strategist reviews it at 07:45; post only the FINAL version.

- **Post: today, 8:30-10:00 IST.**
- **Clash to settle (strategist):** yesterday's review gave this same morning to the 30 Dec post ("The slow step was a
  copy, not the AI") and said Thursday's post could wait for Mon 4 Jan. Only one goes out this morning. This text has no
  "today" or "yesterday" in it, but its video shows 2027, so it reads best before or just after New Year's Day.
- Attach **`reel-linkedin.mp4`** as a native video (14.1 s).
- Reply to every comment in the first hour.

---

I shipped 12 blend modes for text. They all worked.
Half of them looked broken.

I build Hinterlay, an Android editor that puts text behind you in photos and videos. Blend modes mix the letters'
colour with the picture under them, the way layers mix in a design tool.

The maths was right. But text starts out white, and white is the worst colour to test with:
→ in Multiply, Darken and Burn, white letters vanish
→ in Screen, Lighten and Dodge, they look exactly like Normal

So you tap six of the options and get either nothing or no change. Correct, and useless. Anyone would call that a bug.

I didn't touch the blending code. I changed what the options look like:

1. Each mode is now a small tile drawn on your own picture, at the frame you're on. You see the result before you tap.
2. The photo editor says it in one plain line: white letters vanish in Multiply and look plain in Screen; a colour in
between shows every mode.

The same idea runs through the app now. The 3D looks in the video are tiles of gold, chrome and holo letters, not a
list of names.

What I'd pass on: a feature that is correct but looks wrong is a broken feature. Before you debug the code, check
what the default shows a first-time user.

Hinterlay is free on Google Play:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

What's a feature you fixed without changing how it works?

#BuildInPublic #ProductMarketing #AndroidDev

---

## Hashtags (3)

| Tag | Why |
|---|---|
| #BuildInPublic | a real miss in my own product and what changed |
| #ProductMarketing | the lesson is about what a first-time user sees, not about code |
| #AndroidDev | blend modes and option previews are their daily work |

## Notes for the owner

- **It's written in your voice, so check it reads true to you**, above all "Anyone would call that a bug": the notes
  say the modes "read as broken", not who said so or how you found out.
- Alternative hook: "The fix for my 'broken' blend modes was a row of thumbnails."
- The video shows 3D looks on a photo, not blend modes. The line "The 3D looks in the video are tiles..." links the two.
- About 240 words. No series number (D-006). Nothing describes the maker as one person (D-003). No other app is named
  ("a design tool" is generic).
- Fact check (CLAUDE.md unless noted):
  - "12 blend modes": video editor Blend panel, `TextBlend`, 12 Android `BlendMode`s (notes of 2026-12-19).
  - "They all worked", white vanishing in Multiply/Darken/Burn and looking like Normal in Screen/Lighten/Dodge, "which
    read as broken": notes of 2026-12-20 (video editor batch, Blend). "Half of them" = those six of the twelve.
  - "Each mode is a tile drawn on the current frame": same notes (`blendSample`), video editor.
  - The plain line in the photo editor: the Effects tab > "Blend with the photo" text, seen on screen in today's
    recording ("White letters vanish in Multiply and look plain in Screen: a colour in between shows every mode").
    The photo editor shows chips with that line, not picture tiles; the post keeps the two apart (point 1 = video,
    point 2 = photo). If you'd rather not split hairs, cut "at the frame you're on".
  - "I didn't touch the blending code": the notes say the modes "were computing correctly" and list only the tiles and
    the photo-editor option as changes. Check it matches your memory.
  - 3D looks shown as tiles of letters: today's recording (Effects > 3D look: "Ab" tiles in silver, gold, rose, chrome,
    ice, holo).
  - "Puts text behind you in photos and videos": `store/listing.md`.
- Not claimed on purpose: any number of users who reported it, any change in usage after the fix (not measured).
- Video alt text: "A holographic 3D 2027 appears behind a woman sitting with her phone. In the Hinterlay photo editor
  the 2027 grows, then changes look: silver, gold, rose, chrome, ice, holo. End card: Hinterlay, the cut-out runs on
  the phone, free on Google Play, made by Ashutosh Pandey."
