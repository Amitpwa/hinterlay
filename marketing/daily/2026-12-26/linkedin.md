# LinkedIn: 2026-12-26 · Build log #4 (pillar A, community: #NameBehindYou)

Post window: Sat 26 Dec, 8:30-10:00 IST. If you're posting yesterday's kit in this slot, give this one Sun 27 Dec or a
weekday morning (it has no date words); two posts in one morning compete with each other.
Attach `reel.mp4` as a native video. Reply to every comment in the first hour.

---

"Puts text behind the subject."
That's how I describe my app. It isn't how people search for it.

Many of them want something simpler: their name on a photo.

I build Hinterlay alone, an Android photo and video editor. When I took the Play Store listing beyond English, I
didn't want to just translate my own sentence. I wrote each version around the words people use for the same wish:

→ Hindi: name art
→ Spanish: nombres en fotos
→ Portuguese: nome em foto
→ Indonesian: nama di foto

Same feature, no new code. But "text behind the subject" describes what the software does, and "your name on your
photo" describes what the person gets.

If you're writing a store page, a landing page or a CV, try this:

1. Write down how you describe it.
2. Write down what someone would type to find it, in their own language.
3. If the two don't match, lead with the second.

So this week's demo has no clever caption. It's a name: type it, pick a font, make it big. It stays behind you.

I'm also starting a small thing called #NameBehindYou. Put your name, a friend's or your pet's behind you in a photo
and post it with the tag. I'd love to see them.

Hinterlay is free on Google Play:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

What do your users call your product, and is it what you call it?

#BuildInPublic #ProductMarketing #AndroidDev

---

## Notes for the owner

- Alternative hook: "Same feature, four languages, zero new code: I changed the words, not the app."
- Fact check:
  - Four local phrases: `store/translations/listings.json` (each is in that language's full description) and the
    2026-12-13 "Translated listings" note in CLAUDE.md, which says they were written around local search terms.
  - "Many of them want ... their name on a photo" is a judgement, not a measurement: the notes hold no search volumes
    or listing results. Soften it if you don't agree, and don't answer comments with numbers unless you've checked Play Console.
  - "Your name, a friend's or your pet's": `store/listing.md`, "Name art and name on pic".
  - The three steps: recorded today on the emulator with the capture build of 2.2 (no export was run).
  - "No new code" refers to the listing change only.
- If someone asks: the *listing* is in 5 languages, the *app itself* is still in English (localisation is an open to-do).
- #NameBehindYou starts here: please check the tag on Instagram before posting, I couldn't see whether it's already in use.
  STRATEGY.md suggests a repost every Saturday; the captions don't promise a schedule, so you're free to decide.
- Video alt text: "The word NAME appears behind a woman. In the Hinterlay app, the name MAYA is typed, restyled and enlarged behind a woman on the floor, then RAHUL appears behind a man."
