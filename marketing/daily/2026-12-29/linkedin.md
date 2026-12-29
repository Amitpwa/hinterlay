# 2 · LinkedIn: Tue 29 Dec 2026 · 0 crashes, and the crash on my own phone

Status: DRAFT · the strategist reviews it at 07:45; post only the FINAL version.

- **Post: today, 8:30-10:00 IST.** This kit ran late (about 10:15), so that window has passed: post it once it's FINAL, or
  keep it for a free weekday morning. The text has no "today" or "yesterday" in it.
- Attach **`reel-linkedin.mp4`** as a native video.
- Reply to every comment in the first hour.

---

My dashboard said 0 crashes in 28 days.
My own phone had crashed the night before, exporting a 1080p video.

To be fair to the dashboard, it may simply not have caught up yet. But I only found that crash because it was my phone,
and I could plug it in and read the log. If it had been yours, I'd probably never have known.

I build Hinterlay. It puts your name, or any text, behind you in photos and videos. There's no QA team, so the
next version gets crash reporting.

Adding it took one more lesson. In the release build, the crash reporter never started. The step that shrinks the
app had removed code the reporter needs to start, and nothing on screen told me.

I only found out because I made a test build that crashes on purpose, three ways:
→ a normal app crash
→ a crash inside the native audio code
→ an error the app recovers from, which users never see

All three now arrive with readable names. The cost is about 1.5 MB more per phone.

I also set some limits. Nothing is sent until you accept the privacy policy, it has its own off switch, and file paths
and links are stripped from the error messages I log myself.

What I'd pass on: a quiet monitor and a broken monitor look the same. Before you trust a zero, cause one failure on
purpose and watch it arrive.

Hinterlay is free on Google Play:
https://play.google.com/store/apps/details?id=com.hinterlay.app&referrer=utm_source%3Dlinkedin

When did you last test the thing that's supposed to tell you something broke?

#BuildInPublic #AndroidDev #MobileDev

---

## Hashtags (3)

| Tag | Why |
|---|---|
| #BuildInPublic | a real mistake and what changed |
| #AndroidDev | release builds and crash reporting are daily work for them |
| #MobileDev | the lesson holds on any mobile platform |

## Notes for the owner

- **It's written in your voice, so check it reads true to you**, above all "I'd probably never have known" and the reasons.
- Alternative hook: "I made my app crash on purpose, three ways. The crash reporter missed all of them."
  (Only use it if you remember it that way: the notes say the reporter never started, not how many tests it missed.)
- The video shows the app's effect, not crash reporting. The line "It puts your name ... behind you" links the two.
- No series number (D-006). The post doesn't say 2.6 is live, because the notes only say it was sent for review on 26 Dec.
- Fact check (all in CLAUDE.md):
  - 0 crashes in 28 days, and the phone's log with the 1080p export crash of 18 Dec, 21:56: notes of 2026-12-19. Phone:
    Moto G85, the Play version 1.9. That crash was fixed in the 2.0 code.
  - "May not have caught up yet" is my caution, not something the notes establish.
  - The reporter never started in the release build until a keep rule was added; crash types Java, native and
    non-fatal; the native test landed in the audio code (`rnnoise_process_frame`); readable names: notes of 2026-12-26,
    "Crashlytics". Tested on the **emulator**, not on a phone.
  - About 1.5 MB per phone from Play: same notes, an estimate. (The all-in-one APK grew from 27.1 to 32.4 MB.)
  - Off until the policy is accepted, own switch (More > Send crash reports, on by default), scrubbed messages: same notes
    and `cloud/Crash.kt`. The scrubbing covers the errors the app logs itself, not automatic crash reports.
  - "The next version": versionCode 20, not released. If it's live when you post, change that line.
- If asked which service: Firebase Crashlytics. Don't say "no data collected" (D-003).
- Video alt text: "2027 and the word NAME appear in huge letters behind a woman laughing at her laptop, then BHAI, BESTIE
  and DIDI behind three other people. End card: Hinterlay, the cut-out runs on the phone, free on Google Play."
