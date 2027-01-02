# Strategist review · Sat 2 Jan 2027

The kit arrived on time (07:14); this review ran at about 09:10. The drafts were close in words and weak in one
place, proof: the reel is a rendering, not app footage, because the emulator was in use by another session at 07:00
and still at 09:10. The finals are in `instagram.md` and `linkedin.md` (both `Status: FINAL`). Both reels were
re-rendered to remove a flaw in the picture. D-001 was retired and D-008 added (`marketing/DECISIONS.md`). Installs
and money are in `marketing/private/strategist-log.md`, not here (public repo).

## Scores (1 = weak, 5 = strong)

### Instagram reel

| Criterion | What it asks | Draft | Final | What moved it, or why it didn't |
|---|---|---|---|---|
| Hook | Does the first second show the result, with motion? | 4 | 4 | 0-0.6 s the name across her face, then a hard cut to the same name behind her. Six words on screen. The motion is a cut and a slow push, not a rise |
| Search fit | Keyword in the caption's first line, on screen and in the alt text? | 4 | 5 | "Name on photo" opened all three already. The supporting phrase people type, "add name behind photo", was only in the notes: it now opens the how-line and is in the alt text (D-008) |
| Proof | Real app, current build, claims sourced? | 2 | 2 | No app footage and no app export. Every claim is sourced and the file says plainly what the reel is, but D-005 is not met. Could not be raised: the emulator was busy both times |
| Difference | Does it show what others can't? | 4 | 4 | One photo, the name on her and then behind her: the thing the big name-art apps don't do. Three fonts behind the same person |
| Ask | One ask that grows reach? | 4 | 4 | Sends on the end card, names in the caption and the pinned comment (D-002). The inbox is empty, so the comment line matters |
| Craft | Safe area, pacing, legibility, cover | 3 | 4 | The cut-out carried a piece of the white cushion beside her face; it sat in front of the N and the Y and looked like the effect failing. Removed in every scene; cover remade. Captions sit at y 290-450, the name at y 545-840; the last letter reaches the right edge, above the height of Instagram's buttons |
| Rules | The owner's instructions and our policies | 5 | 5 | No credit line, no other app named, nothing about who or how many built it, no upload claim, the reel is not called "made in Hinterlay" |

Proof is the one score below 4 and it could not be fixed by editing. See "Why no app footage".

### LinkedIn post

| Criterion | Draft | Final | What moved it |
|---|---|---|---|
| Hook | 5 | 5 | Two short sentences, a contrast the reader can check |
| Story | 4 | 4 | A real observation with the search phrases quoted. Not 5: no decision follows it yet (the store description is unchanged) |
| Takeaway | 4 | 4 | "The name you give a feature while building it is a working title" |
| Accuracy | 3 | 5 | "Nobody searching for it does" was wrong by our own lists: "subject" is one of Google India's suggestions after "text behind". The hook now says what the lists show: people who want it for their own photo type something else |
| Length | 5 | 5 | About 225 words |

## What changed and why

### Instagram
1. **The picture: the cushion is gone from the cut-out.** In the draft, a white piece of cushion to the right of her
   face was part of the cut-out, so it covered the lower half of the N and the Y. On a reel whose whole point is "the
   name goes behind you", a letter hidden by a cushion reads as a mistake. `clean_fg.py` writes a cleaned copy of the
   cut-out (the app's own asset is untouched), `stills.py` and both storyboards use it, both reels were rendered
   again, and the cover was remade from the new reel.
2. **The caption's how-line starts with the search phrase.** "How to add your name behind a photo: open the photo and
   type the name ...". People type "add name behind photo" and "how to write name behind photo" (scout, 2 Jan). The
   first line and the first frame keep the main keyword, "name on photo".
3. **The alt text** carries the supporting phrase once.
4. **The note at the top** now says in one place what the reel is and isn't, so nothing in a reply or a story calls
   it an app recording.
5. **Left as it was:** hook, order, timings, end card, hashtags, pinned comment, story poll, comment plan. The draft
   followed the brief and the decisions; these scored 4 or more.

### Why no app footage
- At 09:10 the emulator showed the main debug app in the video editor, and a photo clip was added to it between two
  screenshots a minute apart: another session was working there. The rule is to leave it alone. The debug app also
  shows test ads, so it is never a source of footage.
- The phone is never used for recordings.
- A rendering is honest as long as it isn't called an app recording, and the before/after idea survives it. But it is
  the third kit in a week whose proof depended on the emulator being free (30 Dec: storage full; today: in use).

### LinkedIn
1. **The hook no longer overclaims.** Draft: "Nobody searching for it does." Final: "People who want it for their own
   photo type something else." The sentence two paragraphs down changed the same way.
2. **Slot:** today by 10:00 IST if seen in time, otherwise Mon 4 Jan, 8:30-10:00 IST. Nothing in it is dated.
3. **Close to the 26 Dec post?** Both start from search suggestions. That one was about when to check them; this one
   is about what to call a feature. Seven days apart and a different takeaway: it goes out.
4. **Left as it was:** the story, the takeaway, the question, the link, the hashtags.

## Data behind the decisions

- **Audience:** the newest revenue entry (30 Dec) still puts nearly all ad views in India, with a thin spread of
  other countries. India-first wording and the 19:00-21:00 IST slot stand. "Name on photo" gives the same suggestions
  in India and the US, so today's reel serves both tracks.
- **Money:** the best week in the log so far, and still tiny; one ad decided much of it. Nothing there can rank one
  reel format over another. Posts keep aiming at installs.
- **Results:** `metrics.md` is still empty. D-001 therefore ends by the calendar, not on evidence, and D-002 and
  D-005 (both due in the weekly review of 3 Jan) cannot be judged either unless numbers are pasted first.
- **Search** (scout, 2 Jan): "name behind photo" brings "add name behind photo", "how to write name behind photo",
  "how to edit name behind photo"; "add name on photo" brings "in mobile"; "photo before after" brings "kaise kare".
  People describe our effect in plain words and want phone steps. That is D-008.
- **Competitors and creators** (Saturday: how the effect is presented; public pages only, names in
  `marketing/private/competitors.md`):
  - Guides to before/after videos agree on three things: label the halves "Before" and "After", hold the before for
    a beat, and don't rush the after. One lists "speeding through the final result" as a common mistake. Our after
    holds for 2.4 s at the start and 1.4 s at the end; fine for today, and a reason not to shorten it.
  - Tutorials for the text-behind effect show one big generic word behind a person ("ADVENTURE" in the one with an
    example) and take 3 to 6 steps of layers or a prompt. None of the three pages read today shows a person's own
    name, and none gives Android phone steps. A name, on a phone, is still open ground.
  - A large AI image tool presents the effect as "upload and prompt". Our line "No AI prompt, the cut-out runs on
    your phone" answers exactly that.
  - These are tool makers' pages: their advice is a starting guess, not measured on our account.

## Decisions today

- **D-001 (New Year leads every reel) retired.** The season ended on 1 January. Not judged: no numbers.
- **D-008 added:** on name days the caption's how-line opens with "How to add your name behind a photo"; Instagram
  copy says "behind you" or "behind the person", never "the subject". Review 17 Jan.
- STRATEGY.md §5 and §7 were updated to match.

## Watch next

- **Owner, before Sunday 20:00:** paste the reels' numbers into `metrics.md`. Without them the weekly review can't
  judge sends (D-002) or real exports against renderings (D-005), and today's reel is the first clean test of a
  rendering-only before/after.
- **Emulator time for the kit.** Two sessions on one emulator cost today's proof. Keeping 07:00-07:30 free, or a
  second emulator for recordings, would fix it; that is the owner's call.
- **Lohri and Sankranti, 13-14 Jan.** The festival looks are in the version sent to Play on 31 Dec. No post about
  them until that version is live; then a seasonal decision for 7-14 Jan.
- **LinkedIn queue:** the 29 Dec, 31 Dec and 1 Jan posts were never reviewed and still say DRAFT.
- D-007 (a clip of a person moving) comes up on Wed 6 Jan.

## Not verified

- The reel at full speed on a phone: frames were checked on the PC only (eight from the final reel, the LinkedIn end
  card and the cover's 3:4 crop).
- Anything in the app today: nothing was recorded or tapped. "Each text can sit behind or in front" and a script font
  behind a person come from the project notes and the font files, not from a run today.
- Hashtag sizes (Instagram search needs a login); whether this account gets alt text on reels.
- How the chosen sound lines up with the 0.6 s cut (the owner picks the sound).
- Whether the earlier reels and posts went out, and how they did.
- The creator guides' advice: three pages were read through a fetch tool, one only in part.
