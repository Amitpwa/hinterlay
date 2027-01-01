# 2 · LinkedIn: Fri 1 Jan 2027 · My best feature is also how the app fails

Status: DRAFT · the strategist reviews it at 07:45; post only the FINAL version.

- **Post: today, 8:30-10:00 IST.** It is New Year's Day, a public holiday for many readers: if the strategist prefers,
  Mon 4 Jan morning works too. The text has no "today" or "yesterday" in it, but the attached video shows "1 Jan 2027".
- **Queue to settle (strategist):** the 29 Dec ("0 crashes") and 31 Dec ("The feature worked. It looked broken.")
  posts may still be waiting for a morning. Only one goes out per day.
- Attach **`reel-linkedin.mp4`** as a native video (15.6 s).
- Reply to every comment in the first hour.

---

The best thing about my app is also the way it fails.

Hinterlay puts your words behind the person in a photo. When it works, a head covers part of a letter and the picture gets depth. When it doesn't, the head covers the word, and you are left with a photo and a few stray strokes.

You can see the fix in the video below. The name sits high, so her hair hides only the bottom of two letters. That was done by hand. Where the editor first put it, two letters were gone and the name couldn't be read.

Easy for me: I know the move. A new user doesn't. They see a broken result and leave.

So the version now in Play review checks this itself whenever it suggests a design:

• the subject may cover at most 42% of the words
• if it covers more, the words move
• if no place works, the words go in front

The third rule was the hard one. "Text behind you" is the whole pitch, and I wrote a rule that gives it up. But a name you can read in front beats a name you can't read behind.

What I took from it: find the case where your signature feature looks worst, and decide what the product does there before a user finds it for you.

One caveat: so far this is checked on an emulator, not on a range of real phones and photos.

Hinterlay is free on Android:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

Where does your product's best feature fail, and what happens then?

#BuildInPublic #AndroidDev #MobileDev

---

About 250 words. The hook line is 53 characters; with the sentence after it, 108.

## Hashtags (3)

| Tag | Why |
|---|---|
| #BuildInPublic | every post |
| #AndroidDev | an Android product decision; from KEYWORDS.md's LinkedIn list |
| #MobileDev | the lesson applies to any mobile product; not used on 31 Dec |

Not used: #IndieHacker (reads as "one person", D-003), #OnDeviceAI (the post is about a design rule, not the model),
#SEO, #ProductMarketing.

## Notes for the owner

- **Alternative hook:** "I wrote a rule that turns my app's main feature off." (then the same second paragraph)
- **Links:** sources disagree on whether a link in the body costs reach (STRATEGY.md §8). This draft keeps it in the
  body; the other test is the same link as the first comment.
- **No series number** (D-006), nothing about who or how many built it (D-003), no other app named.
- **Lessons used in the last 7 days, not repeated:** autocomplete research (26 Dec), the crash the dashboard missed
  (29 Dec), the slow step was a copy (30 Dec), blend modes that looked broken (31 Dec).

### Fact check

- "Puts your words behind the person": `store/listing.md`.
- "The name sits high ... done by hand ... where the editor first put it, two letters were gone": today's recording
  session on the emulator (capture build 2.6). With "YOUR NAME" in the default font, the R and the N were behind her
  head; the text was dragged up before recording. It was the kit job that did this, not you: the wording is passive
  on purpose. Change it if it doesn't sit right.
- "The version now in Play review": 2.8 (versionCode 21), sent to review 31 Dec 2026 (CLAUDE.md in the main checkout,
  notes of 2026-12-31). **Check before posting:** if 2.8 is already live, write "the newest version" instead.
- "At most 42%", "the words move", "else in front": `EditorViewModel.fitDesign`, `MAX_HIDDEN` (same notes). The rule
  runs when the app suggests a design (instant designs / Do magic), not when you place text by hand: the post says
  "whenever it suggests a design".
- "Checked on an emulator so far": same notes ("NOT checked: a real phone, landscape photos, Hindi words").
- "They see a broken result and leave": an opinion, not a measured number. No user numbers are claimed anywhere.
- "The hard one": only you know whether that is how it felt. Cut the paragraph's first sentence if not.
- The attached video is from the 2.6 capture build, which does not have this rule. The post doesn't say it does.
- The video was rendered by the kit from app footage and an app export; it was not made in the app.
