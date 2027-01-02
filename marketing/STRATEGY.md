# Hinterlay content strategy, v2: Instagram first, LinkedIn second

Status: **v2, 2026-12-26.** It replaces the LinkedIn-first draft of 2026-12-23 because the owner asked for "daily reels
for Instagram to grow my audience ... repurposed for LinkedIn ... making some impact on the revenue side".
Claude prepares; Ashutosh posts. **Nothing is ever posted, uploaded or sent by Claude.**
Keywords live in [KEYWORDS.md](KEYWORDS.md); this file is the plan and the rules.

## 0. The plan in one paragraph

Grow an Instagram account for Hinterlay from zero by answering what people already search for: name art, name DP,
text behind an image, a person or a video. Post one short reel a day that shows the result in the first second, using
real app footage. Every reel ends with one ask (by default "send this to a friend"; the caption invites people to comment a name), and
the names people leave become the next reels. A strategist job reviews every draft against data and competitors
before it goes out ([DECISIONS.md](DECISIONS.md)).
The same reel, with a builder's story on top, goes to LinkedIn to build Ashutosh's name. We measure the chain from views
to Play installs (UTM links) and AdMob. Every Sunday we keep what worked and drop what didn't.

## 1. Goal and funnel: how posts can turn into money

```
reel views -> profile visits -> link-in-bio taps -> Play listing (utm_source=instagram) -> installs
  -> exports (an export can show an interstitial) -> ad revenue, tips, lifetime ad-free
```

Starting point (revenue log, 2026-12-26; the numbers stay in `marketing/private/` because this repo is public): ad
earnings are still cents a week, almost all from India; installs are in the dozens a month; no purchases yet. What
that means for content:

1. **Installs alone barely move money; active creators do.** Content that builds a repeat habit (a name DP for every
   friend, text behind every reel) is worth more than a one-off "wow".
2. **Market mix matters.** AdMob pays much more per ad in the US, UK and EU than in India. That is the industry
   pattern; our own log has too little non-India traffic to measure it yet. So we run two keyword tracks: **global
   English** ("text behind image / person / video") and **India** ("name art", "name DP", "name editing").
   Measure them separately (AdMob by country, Play installs by UTM).
3. **Every shared export advertises us.** Free exports carry the small "Made with Hinterlay" mark, and the
   #NameBehindYou series asks people to post their results.
4. **Paid stays quiet.** Removing the mark needs one purchase (any tip or the lifetime ad-free). Posts never push it;
   replies answer honestly when someone asks.

## 2. Two accounts, two jobs

| | Instagram (primary) | LinkedIn (repurposed) |
|---|---|---|
| Account | Hinterlay app account, **Creator** type | Ashutosh Pandey, personal |
| Audience | people who want the edit: name art, DPs, reels | founders, developers, product people, recruiters |
| Job | reach, then installs | credibility; network and partners; some installs, often from higher-paying ad markets |
| Voice | short, visual, "you"; the founder's "I" only in the caption | first person: decision, number, lesson |
| Made | first, every day | second, from the same reel |

LinkedIn positioning (29 Dec: never "one person", "solo" or "alone", owner's instruction): **Ashutosh Pandey, the
product builder behind Hinterlay.** "I build and ship a real AI product to 178 countries, and I show you how." Headline:
> Product builder. I make Hinterlay: an on-device AI photo + video editor that puts text behind you. Live in 178 countries.

## 3. Instagram setup (one time, by the owner)

- **Creator account, not Business.** Business accounts get a much smaller music library; Creator accounts keep the
  trending sounds a reel needs. Both get Insights.
- Username: **@hinterlay** (live, confirmed 2026-12-29). **Name field** (searchable, separate from the username):
  `Hinterlay: text behind photo` (live). Name and username change in Accounts Center (the name at most twice in
  14 days); an idea for later: `Hinterlay · Text Behind Photo · Name Art`.
- Bio (live since 2 Jan 2027, 127 of 150 characters, the owner's pick; type the line breaks in the app):
  ```
  Put your name BEHIND you in photos & reels
  New name-art idea every day ✦
  Comment your name, it could be next
  Free Android app ↓
  ```
  Not in the bio: any one-person wording (owner) and "nothing uploaded" (live builds send usage data and, until
  versionCode 20, Clarity can capture creation thumbnails). See D-003.
- Link in bio (live): the bare Play link `https://play.google.com/store/apps/details?id=com.hinterlay.app`.
  Instagram adds `utm_source=ig&utm_medium=social&utm_content=link_in_bio` on the way out, so Play Console should
  list these visits under UTM source "ig" (not checked in Play Console yet). Links can only be edited in the app.
- Category Product/service (label hidden), "Show account suggestions" on. A phone number is saved in the
  professional settings with the contact buttons **off** (nothing shows on the profile); WhatsApp is not linked.
- Profile photo: the app icon. Highlights can come later ("How to", "Your names", "Video"); they need stories first.
- Posting from a computer (instagram.com > Create > Post) works for reels: crop **Original**, own cover, caption,
  AI label. The web has no music library, no alt text for reels, no scheduling and no pinning: the sound has to be
  in the file (`marketing/tools/make_reel_sound.py` writes `reel-sound.mp4`), and pinning is done in the app.
- Check Settings > Privacy that public posts may appear in search engine results. Public professional accounts are
  eligible for Google results, so captions do SEO work twice.
- Optional, later: a comment-keyword-to-DM tool that sends the link to anyone who comments "APP". These are
  third-party tools approved by Meta; the owner decides, and checks the price.

## 4. The daily reel formula

- **0-1 s: the result, already happening** (the word rising behind someone), plus 3-6 words on screen holding the
  day's main keyword. No logo intro, no greeting. Instagram's Insights show a skip rate for the first 3 seconds; that
  is the number the first second has to win.
- **1-10 s: how** (real app footage from the capture build, at most 3 steps, a short label each).
- **Last 2-3 s: one ask.** "Send this to a friend" (default since 26 Dec: sends count most for reaching
  non-followers, DECISIONS.md D-002), "Save this" (tips) or "Comment a name" (names days). The caption and the pinned
  comment carry the comment offer, so names keep arriving. One ask on screen.
- **7-16 s in all**, cut so the end flows back into the start (loops count).
- **Safe area:** nothing important above y=270 or below about y=1320 (of 1920), or in the right 120 px, where
  Instagram draws its buttons, username and caption. `make_reel.py` puts captions there.
- **Sound in the file** (owner, 2 Jan 2027: every reel needs sound). `reel.mp4` is the silent master;
  `reel-sound.mp4` is the same picture with our own synthesised soundtrack (`marketing/tools/make_reel_sound.py`:
  the beat drops on the first reveal, a whoosh on each cut, about -14 LUFS) and is the file to post. To use a
  trending sound from Instagram's library instead, post `reel.mp4` and add it in the app. Never a copyrighted file.
- **Cover:** the clearest name-behind frame, with the keyword on it. The profile grid crops to 3:4 (the centre
  1080x1440), so check that crop.
- No photo credit line in reels, captions or descriptions (owner's instruction, 2026-12-26; DECISIONS.md D-004).

## 5. Caption formula (Instagram)

1. **First line, up to about 125 characters** (shown before "more"): main keyword + promise.
   Example: "Name art, but your name sits BEHIND you".
2. One or two lines on how or why. On name and DP days the how-line opens with the phrase people type, "How to add
   your name behind a photo" (D-008).
3. The ask: the reel's own, plus the comment offer when the reel asks for sends (D-002).
4. "Free Android app, link in bio."
5. **Up to 5 hashtags:** 1 series, 2 keyword, 1 broad, 1 audience (pool in KEYWORDS.md).

Also: alt text with the keyword (Advanced settings, where Instagram offers it), a pinned comment that repeats the ask.

## 6. Growing from zero: the owner's 20 minutes a day

- Post every day in the same window. Start at **19:00-21:00 IST**; move it after 3 weeks of Insights.
- **10 minutes before posting:** search the day's keyword on Instagram and leave 5-10 real comments on recent posts
  in the niche (photo editing, name art, typography, reels editing). No "nice pic", no links, no follow-for-follow,
  no engagement pods.
- **First hour after posting:** reply to every comment, ideally with a question back. Copy requested names into
  `marketing/private/inbox.md`; the next kit uses them.
- **Story every day (1 minute):** reshare the reel with a poll or question sticker. Once a week, a link sticker
  (`utm_campaign%3Dstory`).
- **Trial reels:** not useful yet, because at zero followers everyone reached is a non-follower anyway. Once Instagram
  shows the option (professional accounts; guides say from about 1,000 followers), test each kit's alternate hook as
  a trial reel.
- **Collabs:** once there are 10+ good #NameBehindYou posts, invite small creators to a Collab post.
- Be patient with the numbers: new accounts often get a few hundred views per reel. Judge a format on 3+ posts, not one.

## 7. Weekly themes (Instagram first; the LinkedIn angle comes from the same reel)

| Day | Instagram theme (keyword track) | LinkedIn angle |
|---|---|---|
| Mon | How-to: text behind a person, photo (global) | Under the hood: how the on-device cut-out works (+ carousel PDF) |
| Tue | Name DP / name art (India) | Build in public: what shipped, what's next |
| Wed | Text behind video, for reels makers (global) | Engineering story with real numbers (export speed, app size) |
| Thu | Looks: 3D text, curved text, fonts, names + date (both) | Product lesson: design, wording, store listing |
| Fri | "Your names": names from comments (both) | Founder lesson or opinion |
| Sat | #NameBehindYou community, before/after (both) | Light: behind the scenes (optional) |
| Sun | Recap or carousel, for saves; or rest | Rest. The weekly review runs at 20:00 |

Seasonal weeks override the themes, each by its own decision (the first was New Year, 26 Dec-1 Jan: D-001, retired
2 Jan 2027); the weekday still picks the format.
No series numbers in LinkedIn posts while no numbered post is live (D-006). If `marketing/private/inbox.md` holds
names on another day, any day can be a "your names" day.

## 8. LinkedIn: how a reel is repurposed

- Same footage; `reel-linkedin.mp4` swaps the Instagram ask for a builder end card. Upload it natively.
- Post: hook in the first ~200 characters; the story behind today's reel (a decision, a number or a trade-off); a
  takeaway the reader can use; Play link with `utm_source%3Dlinkedin` near the end; one question; 3 hashtags.
- Post **8:30-10:00 IST** (weekdays are strongest) and reply to every comment in the first hour.
- Sources disagree on links: some say a link in the body costs reach, others say a link in the first comment does
  too. Test both over a few weeks and keep whichever does better for us.

## 9. Rules for every kit

- Claim only what `store/listing.md` and `CLAUDE.md` support. Never invent downloads, users, revenue or ratings; use
  an `[owner: fill in]` placeholder.
- **No other apps' names**, even though searches are full of them.
- Footage: our own app on the emulator, recorded from the ad-free **capture build** (`com.hinterlay.app.capture`).
  Never the owner's phone, never the `.debug` app.
- Black/white minimal look, no purple; plain, honest first-person voice; no hype words.
- Video days ("text behind video") need a clip of a person moving, filmed by the owner, in
  `marketing/private/clips/`. No downloaded stock, no test clips. Without one: a photo clip with animated text, and
  "as you move" stays off the screen (DECISIONS.md D-007).
- Don't say a reel was "made in Hinterlay" unless it was (our reels are rendered by `make_reel.py` from app footage
  and template photos).
- Names from comments: first names only, no handles in git. `marketing/private/` is git-ignored because the repo is
  public.
- Play links, with a channel tag so Play Console shows where installs come from:

| Where | Link |
|---|---|
| Instagram bio | `https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dinstagram%26utm_campaign%3Dbio` |
| Instagram story sticker | `https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dinstagram%26utm_campaign%3Dstory` |
| LinkedIn | `https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin` |
| YouTube Shorts | `https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dyoutube` |

## 10. Daily kit layout (v2, from 2026-12-26)

```
marketing/daily/YYYY-MM-DD/
  brief.md             the scout's brief: theme, keyword, hooks, names from the inbox, trend notes
  reel.mp4             Instagram reel, 1080x1920, 30 fps, silent (the master)
  reel-sound.mp4       the same picture with our own soundtrack: the file to post (make_reel_sound.py)
  reel-linkedin.mp4    the same reel with the LinkedIn end card
  reel.json, reel-linkedin.json   storyboards (python marketing/tools/make_reel.py <json>)
  cover.jpg            Instagram cover (check the 3:4 crop)
  instagram.md         1) caption + 5 hashtags, on-screen text, alt text, pinned comment, story, comment plan, time
  linkedin.md          2) post + 3 hashtags, time, fact check, alternate hook
  review.md            the strategist's scores, what changed and why, data and competitor notes
  story.jpg            optional: an app export (9:16) for the story
  footage/             raw emulator recordings (git-ignored)
```

instagram.md and linkedin.md start as `Status: DRAFT` (kit job) and become `Status: FINAL` (strategist). **Post only
FINAL files.** Kits from 2026-12-23 to 2026-12-25 use the v1 layout (reel-caption.md, hashtags.md).
A render over 20 MB is git-ignored by name in `marketing/.gitignore`.

## 11. Measuring: the weekly loop

- **Owner, Sundays, about 2 minutes:** paste each reel's numbers into `marketing/metrics.md`: views, reach,
  % non-followers, average watch time, skip rate, shares, saves, comments, profile visits, follows, link taps; plus
  LinkedIn impressions, comments, profile views and followers.
- **Weekly review job** (§12): reads metrics.md and the revenue log (AdMob by country, installs). If Play Console is open
  in the built-in browser, it also reads installs by UTM source, read-only. It writes `marketing/reviews/YYYY-Www.md`
  (content numbers and decisions, committed) and `marketing/private/YYYY-Www.md` (installs and money, not committed).
- **Decision rules:**
  - A theme earns more days when it beats the median on **shares per reach** and **profile visits per view** over 3+ posts.
  - A keyword track earns more days when it brings **link taps and installs**, not just views.
  - Drop a theme after 6 posts with below-median views and no installs.

## 12. Automation: four jobs that work in sequence

| Job | When | What it does | Writes |
|---|---|---|---|
| `hinterlay-ig-scout` | daily 06:15 | keyword and trend check, reads the inbox, picks today's theme and hooks | `daily/<date>/brief.md`, "Recent finds" in KEYWORDS.md. No git, no emulator |
| `hinterlay-daily-content-kit` | daily 07:00 | pulls main (one way), reads the brief, records footage, renders both cuts and the Instagram cut with our own soundtrack (`reel-sound.mp4`), writes the Instagram then the LinkedIn **draft**, commits and pushes `marketing-videos` | `daily/<date>/*` |
| `hinterlay-content-strategist` | daily 07:45 | reviews the drafts against AdMob/Play data, competitors and the keyword bank, rewrites them into the **final** posts (re-renders when the picture needs it, then remakes `reel-sound.mp4`), keeps the decision log and the competitor watch | `daily/<date>/review.md`, final `instagram.md`/`linkedin.md`, `DECISIONS.md`, `private/competitors.md` |
| `hinterlay-weekly-growth-review` | Sunday 20:00 | reads metrics and money, writes the review, re-ranks keywords, plans next week | `reviews/`, `private/`, KEYWORDS.md |

They run only while the Claude app is open and the PC is awake; a missed run starts at the next launch. If they fire
at once, the kit job waits up to 20 minutes for the brief, and the strategist waits up to 60 minutes for the kit.
**Post the files only once they say "Status: FINAL"** (normally by about 08:30). Every job reads the active decisions
in `DECISIONS.md`; when a decision and the newest weekly review disagree, the later-dated one wins. The prompts live
in `%USERPROFILE%\.claude\scheduled-tasks\<job>\SKILL.md`; pause or edit them in the app's Scheduled section.
The revenue job (`hinterlay-daily-revenue`, 10:00) is separate and unchanged.

## 13. Research notes (December 2026)

Mostly vendor blogs. Treat their numbers as starting guesses, and let our own Insights overrule them.

- **Instagram ranking:** watch time, likes per reach and **sends per reach** weigh most; sends count a little more for
  reaching non-followers; original content gets more distribution than reposts
  ([Buffer](https://buffer.com/resources//instagram-algorithms/), [Later](https://later.com/instagram-algorithm/)).
- **Instagram search and Google:** captions, on-screen text and alt text are read; keywords belong in the caption,
  not the comments; public professional accounts can appear in Google results since July 2025
  ([Buffer: Instagram SEO](https://buffer.com/library/instagram-search/), [Metricool](https://metricool.com/instagram-seo/),
  [Toptal](https://www.toptal.com/creator/post/instagram-seo)).
- **Hashtags:** 5 per post at most ([Social Media Today](https://www.socialmediatoday.com/news/instagram-implements-new-limits-on-hashtag-use/808309/)).
- **Hooks and skip rate:** the first seconds decide distribution, and Reels Insights show a 3-second skip rate
  ([SocialPilot](https://www.socialpilot.co/strategy/how-to-go-viral-on-instagram)).
- **Trial reels:** shown to non-followers first, insights after about 24 hours; eligibility reported as 200 to 1,000
  followers depending on the source ([Instagram](https://creators.instagram.com/blog/instagram-trial-reels),
  [Buffer](https://buffer.com/resources/instagram-trial-reels/)).
- **Creator vs Business music:** Business accounts are limited to commercially licensed tracks
  ([Buffer](https://buffer.com/resources/instagram-account-type/), [Soundstripe](https://www.soundstripe.com/blogs/instagram-music-library)).
- **Safe zones:** keep text in the centre, clear of the bottom and right-hand buttons; figures vary by source
  ([Hopper HQ](https://www.hopperhq.com/blog/instagram-reel-size/), [Zeely](https://zeely.ai/blog/master-instagram-safe-zones/)).
- **Posting time, India:** sources disagree (7:30 pm weekdays; 6-9 pm for Reels; mornings); test and use Insights
  ([Buffer](https://buffer.com/library/best-time-to-post-on-instagram), [SocialPilot](https://www.socialpilot.co/insights/best-time-to-post-reels-on-instagram)).
- **LinkedIn:** native video and documents do best; comment quality counts more than likes; the size of the link
  penalty and the effect of hashtags are disputed
  ([Metricool](https://metricool.com/linkedin-algorithm/), [SocialPilot](https://www.socialpilot.co/es/blog/linkedin-algorithm),
  [Hootsuite](https://blog.hootsuite.com/linkedin-algorithm/)).
- **Play Console UTM:** acquisition reports can be filtered by UTM source and campaign; store listing acquisitions
  were replaced by click-based reports from July 2026, so check what the console shows
  ([Google](https://support.google.com/googleplay/android-developer/answer/9859173)).
- **Keyword demand:** Google and YouTube autocomplete, 26 Dec 2026, raw lists in KEYWORDS.md.
- TikTok stays blocked in India; the same vertical file can also go to YouTube Shorts and Facebook Reels.

## 14. Git: one way only

- `marketing-videos` = **main + the capture build + `marketing/`**. It pulls main (`git merge origin/main`) to get the
  product's newest features, and **nothing from it is ever pushed or merged into main**: main is for the product only.
  (Owner's rule, 2026-12-26.)
- The capture build lives only here: the debug app is `com.hinterlay.app.capture`, with no ads, consent form, rate
  prompt or Firebase (`BuildConfig.CAPTURE`, guards in MainActivity, AdsManager, RatePrompt and AdFree). Main's history
  holds that commit merged without its app changes, so it was re-applied after the 2026-12-26 pull. Every later pull
  must keep the flag and its four guards. The kit job checks them after each merge; if they are gone it re-applies
  the app side of the two capture commits (`git diff 502e608^ 58cba17 -- app/`, then `git apply --3way`), and if that
  fails it undoes the merge for the day and says so.
- Never build a release from this branch.
