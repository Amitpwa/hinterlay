# Content decisions (kept by the strategist job)

The strategist (`hinterlay-content-strategist`, daily 07:45) turns data, competitor research and the owner's feedback
into decisions here, and every post follows them. The scout and the kit read the **Active** list every morning.

How this file works:
- Each decision has an ID, a date, the decision, the evidence (with its source), how we'll know it works, a review
  date and a status. Change a decision by moving it to "Changed or retired" with a dated reason and adding a new ID;
  never edit history away.
- If a decision and the newest weekly review (`reviews/`) disagree, follow whichever is dated later. The strategist
  folds each Sunday review in on Monday morning.
- When a decision changes STRATEGY.md, STRATEGY.md is updated in the same commit.
- Public file (the repo is public): no other apps' names, no installs or money. Those live in `marketing/private/`.

## Active

### D-002 · 2026-12-26 · The end card asks for a send; the comment offer moves to the caption
- **Decision:** the Instagram end card asks people to send the reel to a friend ("Send this to a friend who needs
  one"). The caption and the pinned comment carry the comment offer ("Comment your name, I'll make a few this week"),
  which keeps the names loop going. Still one ask on screen.
- **Evidence:** sends per reach are among the strongest ranking signals and count a little more for reaching
  non-followers (STRATEGY.md §13). From zero followers, every view comes from non-followers.
- **Working if:** shares per 1,000 reach go up against the first reels, and names still arrive in the comments.
- **Review:** weekly review of 3 Jan 2027.

### D-003 · 2026-12-26 · Positioning: lines we use, claims we never make
- **Use:** "Your name, behind you" (the big name-art apps put a name on a photo, none we checked puts it behind the
  person); "No AI prompt, the cut-out runs on your phone" (people search for AI prompts for these photos); "Free with ads, or pay
  once" (subscription complaints dominate the low ratings of big editors); "Gold, 3D, and it goes behind you"; for
  video: "stays behind you as you move".
- **Never:** "first", "only", "no watermark", "ad-free" without the purchase, "no data collected" or "no tracking"
  (privacy lines stay about photos and videos), Hindi font support or full-resolution export until checked in the app,
  other apps' names, the maker described as one person in any words ("made/built by one person", "one-person", "one
  developer", "solo", "alone"; owner, 29 Dec; the byline "Made by Ashutosh Pandey" is fine), "nothing uploaded" or "never uploaded" (29 Dec: live
  builds send usage data, and until versionCode 20 Clarity can capture creation thumbnails; say "the cut-out runs on
  your phone").
- **Evidence:** competitor research of 26 Dec (`private/competitors.md`, "Gaps and openings" and "Avoid");
  `store/listing.md` for every claim.
- **Review:** monthly, or when the competitor file changes.

### D-004 · 2026-12-26 · No photo credit line
- **Decision:** no photo credit line of any kind in reels, captions, boards or descriptions.
- **Evidence:** the owner's instruction, 26 Dec 2026.
- **Review:** only if the owner changes it.

### D-005 · 2026-12-26 · Proof over composites
- **Decision:** the hook is a real app export when possible (e.g. the Story 9:16 export), opened by a before frame of
  the same photo, so the first second is a reveal. Steps come from a same-day recording of the capture build of the
  current product, and show only the photo being edited (the `crop` inset in make_reel.py), so nothing important
  sits under Instagram's overlays.
- **Evidence:** creators present this effect as before/after reveals and 3-5 step how-tos (competitor research, 26
  Dec); the draft's footage showed an older interface than the app people install today.
- **Working if:** average watch time and the 3-second skip rate beat the composite-only reels.
- **Review:** weekly review of 3 Jan 2027.

### D-006 · 2026-12-26 · No series numbers on LinkedIn yet
- **Decision:** no "Build log #N" in LinkedIn posts or on the LinkedIn end card while no numbered post is live. The end
  card reads "Made by Ashutosh Pandey". `metrics.md` may keep its own count.
- **Evidence:** `metrics.md` has no posted reel or post yet; a "#4" sends readers looking for #1-#3.
- **Review:** when five LinkedIn posts are live.

### D-007 · 2026-12-30 · Video-day reels need a person who moves
- **Decision:** a "text behind video" reel shows a person moving (walking or turning) with the text staying behind
  them, from a clip the owner films and puts in `marketing/private/clips/`. Until there is one, video days use a
  photo clip with text that animates in, the line "stays behind you as you move" stays in the caption and is never
  put on screen, and the kit does not use downloaded stock or the emulator's test clips. Also: the same photo with
  the same word and look is not the first picture of two reels within 7 days.
- **Evidence:** the 30 Dec reel is real video-editor footage, but nobody moves in it, and its first picture matches
  the 26 Dec reel's. A Play search for "text behind video" (India and US, 30 Dec) returns text-on-video editors; the
  one Android app found that claims a moving subject is far down the list, and the biggest editor's own guide still
  teaches a by-hand method (`private/competitors.md`, watch log of 30 Dec). Movement is the difference we can show.
- **Working if:** video-day reels with a moving person beat the photo-clip ones on average watch time and shares per
  reach (3+ posts each).
- **Review:** Wed 6 Jan 2027 (is there a clip?), then the weekly review of 10 Jan.

### D-008 · 2027-01-02 · On name days, say it the way people type it: "name behind photo"
- **Decision:** on name and DP days the Instagram caption's how-line opens with the phrase people search for ("How to
  add your name behind a photo: ..."), and the alt text carries "name behind the photo" once. Instagram copy says
  "behind you" or "behind the person", never "the subject". The main keyword still leads the first line and the
  first frame; this is the supporting phrase, used once, not a list of keywords.
- **Evidence:** Google India autocomplete, 2 Jan 2027, for "name behind photo": "add name behind photo", "how to write
  name behind photo", "how to edit name behind photo"; YouTube India adds "name behind photo editing" and "how to add
  name behind photo" (scout's brief of 2 Jan; KEYWORDS.md, Recent finds). None of the "name on photo" or "name behind
  photo" suggestions contains "subject". Weak point: autocomplete shows that a phrase is typed, not how often.
- **Working if:** name-day reels with the phrase get more of their reach from search than those without (Reel
  Insights, where Instagram shows the source), over 3+ posts each. If Insights never show it, keep it only as long as
  the phrase stays in autocomplete.
- **Review:** weekly review of 17 Jan 2027.

## Open questions (settle with data or with the owner)

- **Hindi names:** many apps get requests for Hindi and other Indian-script fonts. Does the editor render a Devanagari
  name well with its bundled fonts? If yes, it is a strong India hook. Check in the app before any claim.
- **Store search:** around 20th for "text behind photo", outside the top 30 for "text behind video", "name art",
  "3d text" and "depth clock" (26 Dec check, results vary). Listing changes are the owner's product work, not posts.

## Changed or retired

### D-001 · 2026-12-26 · New Year leads every reel until 1 January
- **Decision:** from 26 Dec to 1 Jan, reels lead with New Year: "2027 behind you", "your name + 2027 behind you",
  the New Year DP. Weekday themes (STRATEGY.md §7) still choose the format and the second keyword (e.g. Wednesday:
  2027 behind you in a video; Friday: commenters' names with 2027). Back to §7 on 2 Jan.
- **Evidence:** Google India autocomplete, 26 Dec: "happy new year 2027" → "photo editing", "images", "wallpaper";
  "new year photo editing" → "prompt", "app", "online free", "ai"; "happy new year name" → "edit", "style", "art";
  "new year dp" → "for whatsapp" (complete lists in KEYWORDS.md). The demand ends with the day.
- **Working if:** New Year reels beat the evergreen ones on reach and % non-followers (weekly reviews of 27 Dec and
  3 Jan).
- **Review:** 2 Jan 2027, then retire.
- **Retired 2 Jan 2027:** the season ended on 1 January, as planned; reels are back on the weekday themes
  (STRATEGY.md §7) from today's kit. **Not judged:** `metrics.md` holds no numbers for any New Year reel, so whether
  they beat the evergreen ones is unknown. If the owner pastes the numbers, the weekly review of 3 Jan can still
  compare them; the result matters for the next seasonal week (Lohri and Sankranti, 13-14 Jan), which needs its own
  decision once the version with the festival looks is live. The seasonal hashtags (#happynewyear2027, #newyear2027,
  #newyeardp) are out of use from today.
