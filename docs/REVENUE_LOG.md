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
