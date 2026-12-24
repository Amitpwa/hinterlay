# Local prices by purchasing power (proposal, 2026-12-24)

## What is already true

- All four one-time products (`tip_small`, `tip_medium`, `tip_large`, `lifetime_ad_free`) are active in
  174 countries, each with a price **in the local currency**. The app shows Play's price as is
  (`ProductDetails.formattedPrice` in `ui/components/MarkToggle.kt` and the Support screen), so a buyer in
  Thailand already sees baht and one in Australia sees AUD. The "$1 / $5 / $20 / $100" in the app is only
  a fallback for when Play hasn't answered yet.
- But the local prices are **exchange-rate conversions of the US price**, not purchasing-power prices.
  Read from Play Console, Small tip ($0.99 US): India INR 95.00, Thailand THB 36.00, Australia AUD 1.69,
  Indonesia IDR 18,000, Brazil BRL 5.49, Philippines PHP 71.00, Pakistan PKR 280.00, Bangladesh BDT 150.00,
  Vietnam VND 26,000, Myanmar MMK 2,000, South Africa ZAR 19.99, UK GBP 0.89, Euro area EUR 1.09.
  So in India the "coffee" costs about the price of a real coffee in the US, and lifetime is ~INR 9,000+.
- No purchase in the last 28 days (Play Console).
- The Play description of the tips still says "It unlocks nothing". Since 2.0 any tip unlocks turning off
  the export mark, so that sentence is out of date (fix it in Play Console when prices are edited).

## Proposed prices

Rule: US price x price-level factor (how far money goes there; rough World Bank style ratios, not exact),
then rounded to a normal-looking local price. Rich markets keep the current conversion. Lifetime is
also brought down in the US, because no one has bought it at $100.

| Country | Factor | Coffee (tip_small) | Lunch (tip_medium) | Big thank you (tip_large) | Lifetime ad-free |
|---|---|---|---|---|---|
| United States | 1.0 | $0.99 | $4.99 | $19.99 | $49.99 (now $99.99) |
| Australia | 1.0 | A$1.69 (as now) | A$7.99 | A$29.99 | A$79.99 |
| United Kingdom | 1.0 | £0.89 (as now) | £3.99 | £15.99 | £39.99 |
| Euro area | 1.0 | €1.09 (as now) | €4.99 | €19.99 | €49.99 |
| India | 0.25 | ₹29 | ₹119 | ₹449 | ₹999 |
| Indonesia | 0.30 | Rp 5,000 | Rp 25,000 | Rp 99,000 | Rp 249,000 |
| Thailand | 0.40 | ฿15 | ฿69 | ฿269 | ฿690 |
| Philippines | 0.35 | ₱25 | ₱99 | ₱399 | ₱990 |
| Vietnam | 0.30 | ₫8,000 | ₫35,000 | ₫139,000 | ₫349,000 |
| Brazil | 0.45 | R$2.49 | R$10.90 | R$44.90 | R$109.90 |
| Mexico | 0.50 | MX$10 | MX$45 | MX$179 | MX$449 |
| Pakistan | 0.20 | Rs 59 | Rs 279 | Rs 1,099 | Rs 2,799 |
| Bangladesh | 0.25 | ৳29 | ৳149 | ৳599 | ৳1,490 |
| Myanmar | 0.25 | K 600 | K 2,900 | K 11,500 | K 29,000 |
| South Africa | 0.45 | R8.99 | R39.99 | R159.99 | R399.99 |

Every other country: use Play's own conversion of the new US prices ("Update local prices" fills them
in), then lower the lower-income ones the same way if they start to show buyers in the revenue log.

## How it gets applied (owner, in Play Console; Claude only reads Play settings)

Monetize with Play > One-time products > product > purchase option `buy` > Set prices > edit the country
rows (or change the US price and let Play convert the rest, then override the countries above). No app
update is needed: the app shows the new prices as soon as Play serves them. Watch the daily revenue
log for buyers per country afterwards.
