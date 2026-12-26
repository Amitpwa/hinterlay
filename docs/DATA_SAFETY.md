# Play Data safety: what Hinterlay really sends, and what to declare

Draft for the owner, 26 December 2026. Nothing in Play Console was changed.
Based on: the code on `main` at 817d8da, the manifest of the shipped 2.6 APK (`releases/2.6/hinterlay-2.6-vc19.apk`, dumped with aapt2), and the official pages listed in section 7 (read 26 Dec 2026).
This is a careful reading of Google's and Microsoft's own pages, not legal advice.

## 1. The problem

The live Play listing says: "The developer says that this app doesn't collect or share any user data" ("No data shared with third parties", "No data collected"). Seen on the public Data safety page of `com.hinterlay.app` on 26 Dec 2026.

That is not true for any build since ads were added. Google's own disclosure for the Mobile Ads SDK says it "collects and shares" IP address, app interactions, diagnostics and the advertising ID automatically. The app also ships Firebase / Google Analytics, Microsoft Clarity, ML Kit and Play's update check. Google's Data safety rules count data sent by SDKs ("irrespective of whether data is transmitted to you or a third-party server") and say Google "may take appropriate action" on a mismatch.

The fix is ordinary: almost every free app with AdMob shows the same four "shared" lines. It does not make Hinterlay look unusual.

## 2. What leaves the phone today

| Source (version) | When it runs | What leaves the phone | Goes to | Evidence |
|---|---|---|---|---|
| Google Mobile Ads SDK 25.5.0 + UMP 3.2.0 | At launch once Google's consent tool allows ads (`MainActivity.kt:106-108`, `AdsManager.kt:101-114`). It initialises for ad-free users too; only ad loads are skipped. | IP address (general location), app interactions (launches, taps, video views), diagnostics (crash logs, launch time, hang rate, energy use), advertising ID and app set ID | Google, for ads, analytics and fraud prevention | AdMob data disclosure page. `com.google.android.gms.permission.AD_ID` is in the shipped 2.6 manifest |
| Firebase Analytics / Google Analytics (BoM 33.16.0) | Only after the privacy screen is accepted and while More > Share anonymous usage data is on (`Cloud.kt:35-48`). From the branch build on, the manifest also keeps it off from process start until then (end of section 4) | App-instance ID, advertising ID, masked IP (city-level location), automatic events (first open, sessions, in-app purchases with product and price), screen views (`Insights.kt:61-75`) and the app's own events (`Track.event`: tool used, export format, font / look / template names, product id on purchase). No typed text, no search terms | Google (Firebase) | Google Analytics data disclosure page, code |
| Firebase anonymous sign-in + Firestore `users/{uid}` and `stats/{day}` | Same switch (`Cloud.kt:91-125`) | Anonymous user id, first/last seen, number of opens, app version, Android version, language tag; daily totals (exports, stickers, shares, purchases). Sign-in also sends IP address and user agent for abuse prevention | Google (Firebase) | Firebase data disclosure page, code |
| Microsoft Clarity 3.10.0 (`clarity-compose`) | Same switch (`Insights.kt:38-58`). Paused on camera, quick camera, video editor, Library, stickers, depth clock, AR (`Insights.kt:36`) | Screen recordings and taps on the other screens, screen names, custom events, Clarity's own random user id; Microsoft says it uses IP-based geolocation. Masked: editor canvas, text field, crop, looks strip, Do magic previews, depth-clock framing, 3D photo, cartoon sticker sheet; on branch `ashutosh/data-safety-check` also creation thumbnails, editor layer chips, font previews, the Share-with-the-world fields and the cartoon sticker word (3.3) | Microsoft (Azure) | Clarity docs and FAQ, code |
| Firebase Crashlytics + Crashlytics NDK (BoM 33.16.0; on main since f99643f, ships from versionCode 20) | Only after the privacy screen is accepted and while More > Send crash reports is on (on by default after acceptance; its own switch, separate from usage data). The manifest sets `firebase_crashlytics_collection_enabled=false`; `cloud/Crash.kt` turns collection on at run time, and turning the switch off deletes unsent reports. Never in debug builds | Crash stack traces (Java and native), handled errors on the video export / decoder paths with custom keys (video size, frame rate, bitrate, GPU or CPU path, encoder / decoder name, clip count, length and similar), device model, Android version, app version, free RAM / disk, orientation, Crashlytics installation UUID. Messages and text keys of the handled errors are scrubbed of file paths and content:// links. No photos, videos, sounds or typed text | Google (Firebase), as the developer's service provider: not "shared" in Play's sense | Firebase data disclosure page (Crashlytics section); code on main: `Crash.kt`, `Cloud.kt` (`crashReports`), `MoreScreen.kt` |
| Firebase Cloud Messaging | Token registered at app start by default (the 2.6 manifest has no opt-out flag). Topic `all` only after notifications are allowed (`Cloud.kt:128-156`) | Firebase installation ID, app version | Google (Firebase) | Firebase data disclosure page |
| Firebase Remote Config | Only when Play reports a newer version (`UpdateManager.kt:103-125`) | Country and language code, time zone, OS version, app id, package name, SDK version | Google (Firebase) | Firebase data disclosure page (this row read from a summary, see section 8) |
| Play In-App Updates (`app-update-ktx` 2.1.0) | Every time the app comes to the front | Device metadata, app version, installed modules; "Data is encrypted", "not transferred to any third parties", deleted after a fixed retention period | Google Play | Play Core in-app updates page |
| ML Kit via Google Play services (subject cut-out, faces, image labels) | When those features run | Photos are processed on the phone. Google's ML Kit disclosure lists only device and app info, per-install ids, performance numbers and error codes "for diagnostics and usage analytics"; not transferred to third parties; HTTPS. Models are downloaded by Play services (`com.google.mlkit.vision.DEPENDENCIES` in the manifest) | Google | ML Kit data disclosure page |
| Play Billing 8.0.0 | On purchase | Payment is handled by Google Play. Google's FAQ: no need to declare what the payment service collects, as long as the app never sees it. The purchase itself does reach Analytics (rows above) | Google Play | Play Data safety help, FAQ on payment services |
| Place stamp (ACCESS_COARSE_LOCATION) | Only when the user taps Place | The app never sends coordinates itself. Android's geocoder turns them into a place name (`Place.kt:33-48`); on most phones that service is run by Google Play services and may look the place up online | Google (system service) | Code |
| Inspire content and live cards (Firestore reads, Coil image downloads) | When Inspire / Home load | Downloads only; nothing beyond the rows above | Google (Firebase) | `Content.kt:126-130` |

Stays on the phone: photos and videos being edited, camera frames, microphone recordings (`filesDir/video/voice`), stickers, creations, the invite code, Library search. The "Share with the world" upload exists in code but is off (`COMMUNITY_SHARING=false`, `Community.kt:34`).

The shipped 2.6 manifest has no `usesCleartextTraffic` and no network security config, so Android blocks plain HTTP for the app (target SDK 36).

## 3. Draft answers, field by field

### 3.1 First questions

| Question in the form | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | Section 2 |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | AdMob: TLS. Firebase: HTTPS. Google Analytics: TLS. ML Kit: HTTPS. Play updates: encrypted. Clarity's docs don't say, but the app cannot use plain HTTP (section 2, last line) |
| Account creation (if the form asks) | Choose the option that says the app has **no accounts** | The anonymous Firebase sign-in is created silently by the app; users never sign up or log in |
| Do you provide a way for users to request that their data is deleted? | **No** (recommended) | Nothing the app holds is linked to a person the owner could find: the Firestore id is anonymous and invisible to the user, Google Analytics deletes only by app-instance id, Clarity can only delete a whole project. Answer Yes only after adding an in-app "Delete my usage data" button (delete the Firestore doc and the anonymous user, reset Analytics data, turn the switch off) |

### 3.2 Data types to tick

Only these seven. Every one: "processed ephemerally" = **No**.

| Category: type | Collected | Shared | Required or optional | Purposes, collected | Purposes, shared | Comes from |
|---|---|---|---|---|---|---|
| Location: Approximate location | Yes | Yes | Required | App functionality, Analytics, Advertising or marketing, Fraud prevention, security, and compliance | Advertising or marketing, Analytics, Fraud prevention, security, and compliance | AdMob (IP), Google Analytics (masked IP), Clarity (IP geolocation), Firebase sign-in (IP), place-name lookup |
| Financial info: Purchase history | Yes | No | Optional | Analytics | – | Google Analytics' automatic purchase event and the app's `purchase_completed` event. Card and payment data are Google Play's, not declared |
| App activity: App interactions | Yes | Yes | Required | Analytics, Advertising or marketing, Fraud prevention, security, and compliance | Advertising or marketing, Analytics, Fraud prevention, security, and compliance | AdMob, Google Analytics events and screens, Clarity recordings, Firestore opens and daily totals |
| App info and performance: Crash logs | Yes | Yes | Required | App functionality, Analytics, Advertising or marketing, Fraud prevention, security, and compliance | Analytics, Advertising or marketing, Fraud prevention, security, and compliance | AdMob (its "diagnostic information" includes crash logs); from versionCode 20 also Crashlytics |
| App info and performance: Diagnostics | Yes | Yes | Required | App functionality, Analytics, Advertising or marketing, Fraud prevention, security, and compliance | Analytics, Advertising or marketing, Fraud prevention, security, and compliance | AdMob, ML Kit; from versionCode 20 also Crashlytics (handled errors, free memory / disk) |
| App info and performance: Other app performance data | Yes | No | Required | App functionality, Analytics | – | Play update check, Remote Config, Firestore (app version, Android version, language) |
| Device or other IDs | Yes | Yes | Required | App functionality, Analytics, Developer communications, Advertising or marketing, Fraud prevention, security, and compliance | Advertising or marketing, Analytics, Fraud prevention, security, and compliance | AdMob (advertising ID, app set ID), Google Analytics (app-instance ID, advertising ID), Firebase installation ID (push, Remote Config), anonymous Firebase id, Clarity's user id, ML Kit per-install id, Crashlytics installation UUID (from versionCode 20) |

Leave everything else unticked: Personal info, other Financial info, Health and fitness, Messages, Photos and videos (but see 3.3), Audio, Files and docs, Calendar, Contacts, other App activity types (see 3.3), Web browsing.

Notes on the judgement calls:
- **Crashlytics** on its own would be collected, not shared, optional, for App functionality and Analytics: Google processes it as Firebase's service provider, and users can turn it off (More > Send crash reports). Play's form has one row per data type for the whole app, and AdMob already makes Crash logs and Diagnostics shared and required, so those answers stay; Crashlytics adds no new tick, only the App functionality purpose (fine to include already if the form is updated before versionCode 20 ships). If AdMob ever went away, both rows would become collected, not shared, optional.
- **Required vs optional.** Google allows "optional" only if all users can opt out. AdMob collects location, interactions, diagnostics and ids for everyone, so those are Required. Purchase history reaches only Google Analytics, which follows the usage-data switch, so it can be Optional.
- **Shared.** AdMob is shared: Google's page says it "collects and shares", and Google's rules treat ad profiles across apps as sharing. Firebase / Google Analytics is collected only: Firebase says it does not pass the data to third parties except its subprocessors and on the developer's instructions. Clarity: Microsoft's FAQ says Clarity "operates as a data controller", which points to shared. Every type Clarity sends today is already marked shared because of AdMob, so this changes nothing, except for 3.3.
- **Anonymous Firebase id as Device or other IDs, not Personal info: User IDs.** Google defines User IDs as identifiers "that relate to an identifiable person" (account ids). Hinterlay's id is random per install. Declaring User IDs would wrongly suggest accounts.
- **App functionality on Approximate location** covers the place-name lookup. It also explains the location permission to a reviewer.

### 3.3 Clarity could see user content: fixed on a branch (option A), not released

**Status (26 Dec 2026, evening):** option A is done on branch `ashutosh/data-safety-check` (not merged, not released; ships in versionCode 20 once merged). A sweep of every recorded screen found five surfaces, not two, and all five now carry `.privatePhoto()`:
1. **Home, "Continue editing" row.** Up to eight thumbnails of the user's own creations (`HomeScreen.kt:147-153` uses `CreationThumb`, `CreationsScreen.kt:86-93`, which has no `.privatePhoto()`). Home is recorded (screen name `create` is not in the paused list). Live 2.5 records Home too.
2. **Photo editor, layer chips.** Each chip shows the first 14 characters of that text layer (`EditorScreen.kt:1193-1197`), unmasked. The editor is recorded from 2.6.
3. **Font picker tiles.** Each tile previews the selected layer's own words in that font (`FontPicker.kt`, the editor's Font tab).
4. **Share with the world sheet** (Inspire > Share your creation): the caption, name-to-credit and email fields, plus the same creation thumbnails. The sheet opens even though sending is off.
5. **Cartoon sticker word field** (`StylizeSheet.kt`, opened from Inspire).

Emulator-checked on the branch build: all five look the same on the phone, the app runs without a crash, and Clarity's log shows its "Mask picture" step on Inspire frames. Not yet seen in a dashboard recording (needs the owner's Clarity sign-in). The cartoon sticker sheet was not opened.

Before the fix:

Clarity captures what is drawn on screen unless a surface is masked (that is why the editor's photo carries `.privatePhoto()` and shows as a placeholder block in recordings), so on builds up to 2.6 these very likely reach Microsoft whenever usage data is on. Not checked in an actual Home recording; the project's masking mode in the Clarity dashboard is also unknown.

Options:
- **A (recommended, now done on the branch): mask them** in the next build. Add `.privatePhoto()` to the `Image` in `CreationThumb` and to the chip label `Text`. Two one-line changes. Then Photos and Other user-generated content stay unticked, and the policy line "your photo and the words you type are always blacked out" becomes true.
- **B: declare them.** Tick Photos and videos: Photos, and App activity: Other user-generated content: collected, Optional, Analytics, and probably shared (Clarity as controller). For a photo app that promises photos never leave the phone, "shares photos" on the listing would hurt more than the two lines of code.

Builds already on phones keep the gaps until users update. **Stopgap that needs no release:** in the Clarity dashboard, set Settings > Masking to **Strict**. Clarity's FAQ says masking "defaults to strict until settings are fetched", so the mode comes from the project settings every installed version downloads at start-up (the same way the Wi-Fi / cellular setting reached every version on 24 Dec). Strict hides all text and images, so recordings show only layout and taps. Switch back once the masked build is out. Not tested on a device.

Order that keeps the listing honest: (1) Clarity to Strict today, (2) update the Data safety form today without Photos, (3) ship the branch (option A) in the next build, versionCode 20.

### 3.4 What the listing would then show (with option A)

- Data shared with third parties: Location, App activity, App info and performance, Device or other IDs
- Data collected: Location, Financial info, App activity, App info and performance, Device or other IDs
- Security practices: Data is encrypted in transit

## 4. Privacy policy: what doesn't match

Files: `app/src/main/assets/privacy_policy.md` (in-app) and `privacy-site/index.md` (the hosted page, dated 26 December 2026; the hosted copy said the same things about Clarity and analytics when read on 26 Dec).

**Status:** every row except the last is fixed in both files on branch `ashutosh/data-safety-check`. The hosted page is not published (the owner publishes it), and `PRIVACY_POLICY_VERSION` is not bumped (owner's call: the policy's own section 14 promises to ask again after a meaningful change). Main has since added a Crash reports paragraph to section 5 and Crashlytics to the third-party list (a91db31); merging this branch onto it is clean (checked with `git merge-tree`).

| Policy says | Reality | Suggested fix |
|---|---|---|
| "Your photo and the words you type are always blacked out" in Clarity (§5) | Not on Home's Continue editing row or the editor's layer chips (3.3) | Fix the code (option A), keep the sentence |
| Home screen: "Photos are processed on this phone and never uploaded." | Same two gaps | Same fix |
| "We receive anonymous usage counts only" (short version) | Also Clarity screen recordings and the advertising ID in Analytics | "We receive anonymous usage data (counts, and screen recordings with your photos and typed words hidden). You can switch it off." |
| Firebase / Google Analytics "record a random install identifier, app version, Android version, language, which screens are opened and counts of actions" (§5) | Also: advertising ID, city-level location from the IP address, purchases (which product, price), anonymous sign-in id | Add those four items |
| §7: face masks use an "on-device face mesh"; "no extra models are downloaded for these features" | Face mesh was removed on 9 Dec 2026 (masks use face detection). ML Kit models for the subject cut-out, faces and labels are downloaded by Google Play services | "Face masks use on-device face detection." and "Google Play services downloads the on-device ML Kit models once; your photo never leaves your phone." |
| §6: "If you allow notifications, you receive occasional tips and updates through Firebase Cloud Messaging." | Fine as written, but Firebase registers a push token at app start even before notifications are allowed (default behaviour, not checked on a device) | Optional: "The app registers with Firebase Cloud Messaging so tips can be delivered if you allow notifications." |
| Nothing about update checks | The app asks Google Play whether a newer version exists, and reads two update settings from Firebase Remote Config | Add one line under §6 or §12 |
| In-app §2: "Android's built-in geocoder turns your coordinates into a place name." | Correct, but the site copy adds "(which may use Google's location service)" | Copy the site wording into the in-app policy |
| §9 "Share with the world" described in detail | Feature is off in every build (`COMMUNITY_SHARING=false`); the policy itself says sending starts only after an update | Fine. When it is turned on, the Data safety form must change too (section 6) |

Also worth knowing (not a policy sentence, but a promise in the code): `Cloud.kt:29` says "Nothing is collected before that" (privacy acceptance). The 2.6 manifest has no `firebase_analytics_collection_enabled=false`, so Google Analytics is on by default from process start until `MainActivity.onCreate` turns it off, and automatic events such as first open may slip through before the privacy screen. **Fixed on the branch:** the manifest now sets the flag to false; accepting the privacy screen turns collection on through `Cloud.analyticsEnabled` (`Cloud.kt:35-39`, called from `MainActivity.kt:203`), and `Cloud.init` applies it again at every launch (`Cloud.kt:42-47`). Firebase saves that runtime choice, and it overrides the manifest. Checked in the merged debug manifest and the code; not run on a device (debug builds have no Firebase).

## 5. Other Play Console answers to look at (not seen from here)

- App content > Advertising ID: must be "Yes", used for Advertising and Analytics. The shipped manifest has the AD_ID permission.
- Firebase console > Project settings > Integrations / Analytics data sharing: if "Google products and services" sharing is on, consider marking Analytics data as shared as well. The AdMob–Firebase link has the same question.
- Clarity dashboard > Settings > Masking: note which mode is set, and use Strict until the masked build is out (3.3).

## 6. When this must be redone

- "Share with the world" turned on: add Photos (collected, optional, App functionality), Personal info: Email address (optional) and Name (credit), and the deletion answer becomes Yes (the policy already offers removal by email).
- Any new SDK (another ad network, Facebook SDK for Instagram sharing) or new permission.
- Clarity's masking changes (3.3).

## 7. Sources (read 26 Dec 2026)

- Google Mobile Ads SDK, Play data disclosure: https://developers.google.com/admob/android/privacy/play-data-disclosure (covers 25.6.0; the app ships 25.5.0)
- Firebase, Play data disclosure (includes Crashlytics): https://firebase.google.com/docs/android/play-data-disclosure
- Google Analytics for Firebase, data disclosure: https://support.google.com/analytics/answer/11582702
- ML Kit, data disclosure: https://developers.google.com/ml-kit/android-data-disclosure
- Play Core in-app updates, "Data safety" section: https://developer.android.com/guide/playcore/in-app-updates
- Play Console Help, Data safety: https://support.google.com/googleplay/android-developer/answer/10787469 (definitions, SDK rule, payment-service FAQ)
- Microsoft Clarity mobile SDK and FAQ: https://learn.microsoft.com/en-us/clarity/mobile-sdk/mobile-sdk-overview , https://learn.microsoft.com/en-us/clarity/faq , https://learn.microsoft.com/en-us/clarity/setup-and-installation/data-retention
- Live Data safety section: https://play.google.com/store/apps/datasafety?id=com.hinterlay.app&hl=en
- Hosted privacy policy: https://amitpwa.github.io/hinterlay-privacy/

## 8. Not confirmed

- Clarity's terms of use did not load, and Microsoft publishes no data list or Play guidance for the mobile SDK in the pages read. The "shared" call for Clarity rests on one FAQ sentence.
- No Google page describes what UMP or Play Billing Library collect for the form. Both are treated as covered by the AdMob and payment-service answers.
- The Firebase Remote Config row and two Play Help details (the 90-day deletion badge and parts of the "optional" FAQ) came from page summaries, not verbatim text.
- The branch's new masks were not seen in a Clarity dashboard recording, and Google Analytics staying off until acceptance was not run on a device (see 3.3 and the end of section 4).
- The Crashlytics rows (sections 2 and 3.2) follow the planning session's reading of Firebase's page. Its code claims (switch, default, consent gate, never in debug, deleting unsent reports, scrubbing, custom keys) were re-checked here against main.
- Not checked on a device: the push token at start-up, Analytics before the privacy screen, and Clarity actually capturing the Home thumbnails or layer chips in a recording.
- The Firebase and AdMob consoles were not opened, so data-sharing settings there are unknown.
