# LinkedIn: 2026-12-23 · Build log #1 (pillar B, build in public: the intro post)

Post window: Wed 23 Dec, 8:30-10:00 IST. Attach `reel.mp4` as a native video (not a YouTube link).
Stay for the first hour and reply to every comment with a real sentence (comments weigh more than likes).

---

I put text behind people for a living now. Well, my phone does.

Since October I've been building Hinterlay alone: an Android photo and video editor that finds the person in your
photo and slides your words behind them. The magazine-cover look, in a few taps.

Yesterday version 2.2 went live on Google Play in 178 countries. It now has a full video editor: keyframes,
23 effects, voice-over with AI noise clean-up, text to speech and subtitles.

What "solo" meant in practice:
→ Design: a black-and-white UI, no accent colour, so the photo is the hero
→ Android + ML: the subject cut-out runs on the phone. Your photos are never uploaded
→ Video engine: moved export to the GPU. A 1080p export on a mid-range phone went from about 4 minutes to 68 seconds
→ Shipping: store listing in 5 languages, ads, in-app purchases, Play policy reviews, and many releases since 1.0

Three things I'd tell anyone building alone:

1. Privacy can be the feature. "Nothing leaves your phone" is a design constraint that made the product better, not smaller.
2. Measure on a real mid-range phone. My emulator lied to me more than once; the real device settled every argument.
3. Ship, then listen. The biggest fixes in 2.x came straight from using my own app on my own phone.

Starting today I'll share a build log here: what I shipped, what broke, and the numbers behind it.

If you've ever wanted your name huge behind you in a photo, try it and tell me what's missing:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

What would you want to see first: the on-device AI, the video engine, or the business side of a free app?

#BuildInPublic #AndroidDev #IndieHacker

---

## Notes for the owner

- Hook = the first two lines (LinkedIn cuts at about 210 characters before "...more"). Alternative hook to A/B on a
  later repost: "One developer. 178 countries. Zero servers touching your photos."
- The closing question is there on purpose: replies are the strongest reach signal.
- Facts check (all from CLAUDE.md notes): 2.2 published 2026-12-22, 178 countries, 5 listing languages, 23 video
  effects, 1080p export ~4 min (owner's run before the rework) -> 68 s (Moto G85 bench, 2026-12-18).
  "Since October" = first Play release, October 2026. Change it if you started earlier and want to say so.
- Link in the post costs some reach. If you prefer reach today, remove the link line and write
  "Link in my Featured section" (add the Play link to your LinkedIn Featured once; it serves every post).
- Video alt text: "Short demo: big words appear behind people in photos, then screens of the Hinterlay app."
