# Hinterlay revenue log

One entry per daily check, newest first. Read-only: numbers come from the AdMob and Play Console
web pages (owner's account, built-in browser). Nothing is changed there. Money in USD unless noted.

Ad units: interstitial `hinterlayInterstitial` (/8331989927), native `hinterlayNative` (/4500954841),
banner `hinterlayBanner` (/4584316601); app ~7263459991.

How to read the AdMob columns:
- **Match rate** = matched / requests (did Google have an ad).
- **Show rate** = impressions / matched (did the app actually show the ad it got). A low show rate
  means ads are loaded "just in case" and thrown away.
- **eCPM** = earnings per 1,000 impressions.

---

## 2026-12-23 (second check, about 10:15 IST)

The first entry below was written at 08:30 the same day, so the 7-day and Play numbers have not moved.
New here: the per-day split and yesterday's figures.

Version live: 2.2 (versionCode 15), 100% rollout (Play dashboard: "31 hours ago").

### AdMob, last 7 days (Dec 16-22, AdMob Network report, all countries)

| Ad unit | Earnings | eCPM | Requests | Match rate | Matched | Show rate | Impressions | Clicks |
|---|---|---|---|---|---|---|---|---|
| Interstitial | $0.04 | $1.23 | 86 | 100% | 86 | 34.9% | 30 | 1 |
| Native | $0.02 | $0.39 | 168 | 78.6% | 132 | 33.3% | 44 | 2 |
| Banner | $0.00 | $0.03 | 26 | 50.0% | 13 | 100% | 13 | 0 |
| **Total** | **$0.05** | **$0.63** | **280** | **82.5%** | **231** | **37.7%** | **87** | **3** |

No rewarded unit in the report.

Per day (added up from the ad unit + date table; earnings worked out from eCPM x impressions, because
AdMob rounds to whole cents):

| Date | Earnings (approx.) | Requests | Matched | Impressions | Show rate |
|---|---|---|---|---|---|
| Dec 16 | $0.013 | 47 | 35 | 17 | 49% |
| Dec 17 | $0.002 | 11 | 11 | 1 | 9% |
| Dec 18 | $0.018 | 36 | 36 | 15 | 42% |
| Dec 19 | $0.013 | 77 | 65 | 20 | 31% |
| Dec 20 | $0.004 | 80 | 56 | 22 | 39% |
| Dec 21 | $0.004 | 25 | 24 | 12 | 50% |
| **Dec 22 (yesterday)** | **$0.00** | **4** | **4** | **0** | **0%** |

Yesterday was 3 native requests and 1 interstitial request (the interstitial row was off the first
table page; it is the difference from the unit total). No banner requests.

By country: India has 225 of 280 requests and 79 of 87 impressions (interstitial 76 requests / 25 shown
at $1.40; native 123 / 41 at $0.39; banner 26 / 13 at $0.03). Others: Myanmar 3 impressions, Palestine 3,
South Africa 2, Iran 0. Native got 0% match in Palestine, Russia and "Unknown region" (12 requests each).

AdMob Home: today so far $0.00, this month so far $0.12, last month $0.00; the $10 earning minimum is
not reached. Against the previous 7 days: earnings -20%, requests +75%, impressions +314% (87 vs 21),
eCPM -81% ($0.63 vs $3.26). Account approved, ad serving enabled.

### Play Console, last 28 days vs previous 28

- Device acquisitions 37 (+118%), first opens 25 (+79%), monthly active devices 21 (+50%).
- Latest release: installs 1, install base 4.55%. Average rating 5.00. Crash / ANR rate: no data.
- Revenue "-", ARPPU "-", buyers "-": **no purchases**, so Order management was not opened.

### What this says

- Compared to the 08:30 entry: nothing changed, as expected after two hours.
- **Yesterday had almost no ad activity**: 4 requests, no impressions. Dec 22 is also the day 2.2 went
  live. With about 21 active devices a month, a day with hardly any users is the likeliest reason, and
  late AdMob data is possible. A fault in 2.2 can't be ruled out from these numbers: the 4 requests were
  all matched, so loading works, but no ad has been counted as shown since the release. If Dec 23 and 24
  also show 0 impressions while the app has users, check ads in the 2.2 build.
- Four times the impressions earned slightly less than the week before. The previous week's $3.26 eCPM
  came from only 21 impressions, so it was not a level to expect again.
- Show rate over the week is 38%, still low (reasons in the entry below).

### Changes since last entry

- Play: no new release; 2.2 is still the latest.
- Code: no app commits on this branch. Eight ad-related files (`AdsManager`, `EditorBanner`,
  `NativeAdCard` and the screens using them) have uncommitted edits here; not in any release, so they
  can't have affected these numbers.

---

## 2026-12-23 (first entry; baseline)

Version live: 2.2 (versionCode 15), published 2026-12-22 (Play dashboard: "29 hours ago").

### AdMob, last 7 days (AdMob Network report, all countries)

| Ad unit | Earnings | eCPM | Requests | Match rate | Matched | Show rate | Impressions | Clicks |
|---|---|---|---|---|---|---|---|---|
| Interstitial | $0.04 | $1.23 | 86 | 100% | 86 | 34.9% | 30 | 1 |
| Native | $0.02 | $0.39 | 168 | 78.6% | 132 | 33.3% | 44 | 2 |
| Banner | $0.00 | $0.03 | 26 | 50.0% | 13 | 100% | 13 | 0 |
| **Total** | **$0.05** | **$0.63** | **280** | **82.5%** | **231** | **37.7%** | **87** | **3** |

By country: India is almost everything (interstitial 76 requests / 25 impressions at $1.40 eCPM;
native 123 / 41 at $0.39; all 26 banner requests). A few requests from Myanmar, South Africa,
Palestine, Iran, Russia; native in Palestine, Russia and "Unknown region" got 0% match (12 requests each).

AdMob Home: still below the $10 earning minimum (identity verification / payment method not unlocked yet).

### Play Console, last 28 days vs previous 28

- Device acquisitions 37 (+118%), first opens 25 (+79%), monthly active devices 21 (+50%).
- Installs (dashboard tile) 1, install base 4.55%. Average rating 5.00. Crash / ANR rate: no data (too few users).
- In-app purchases: Revenue "-", buyers "-": **no tips and no lifetime_ad_free purchase** in 28 days.

### What this says

- Earnings are tiny because the audience is tiny (about 21 active devices a month, mostly India),
  not because of fill: match rate is fine (82.5%, interstitial 100%).
- **Show rate is low (38%)**: about 2 of every 3 ads the app fetches are never shown. Cause in the
  code: an interstitial and an export native ad are preloaded as soon as the app starts
  (`AdsManager.initializeIfAllowed`), but most sessions never export, so they expire unseen;
  native cards in Inspire/Library/More load when composed, even if the user never scrolls to them.
  This does not lose money directly, but it wastes data/battery and AdMob counts it against the app.
- Banner earns almost nothing ($0.03 eCPM, 50% match) while taking a strip of the editor.
- Interstitial is the best unit by far ($1.23-1.40 eCPM in India). Native is a third of that.
- At $100, `lifetime_ad_free` is far out of reach for Indian users (about ₹8,500); no one has bought.

### Changes since last entry

None (first entry).
