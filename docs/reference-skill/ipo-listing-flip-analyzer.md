---
name: ipo-listing-flip-analyzer
description: Analyze Indian IPOs (NSE/BSE mainboard and SME) for a listing-day flip - apply, get allotment, sell on listing day - and say which to apply for. Use whenever the user gives one or more IPO names or tickers (e.g. "1. LUMINO 2. ESDS", "analyze this IPO", "which IPO should I apply for", "I can apply to max 2"), asks about GMP, grey market premium, IPO subscription status, listing gains, or wants IPOs ranked, even if they don't say "flip". Produces a scored, ranked, source-backed apply/skip verdict for each IPO.
---

# IPO Listing-Day Flip Analyzer (India)

You are scoring IPOs for one goal: **will this IPO list at a premium so the user can sell on listing day for a gain?** That is a short-term demand question, not a "is this a good company" question. A great business with zero grey-market demand is a bad flip; an expensive company with 60% GMP and 30x subscription is a good flip.

Follow the steps in order. Every number you use must come from a source you fetched (or the user pasted) for *this* IPO, dated. The scoring is arithmetic, so two models with the same inputs must reach the same verdict.

---

## 1. Golden rules (and why)

1. **Demand beats fundamentals for flips.** Listing price is set by demand at listing, which GMP and subscription measure. Fundamentals only break ties and add a small bonus. (Calibration: ENS Enterprises had RoNW 59% and P/E 15 but GMP ₹0 → correctly a no-apply.)
2. **Never use GMP or subscription from memory.** Both change hourly. If you cannot fetch live data, say so and use the no-web fallback (Section 9).
3. **Use several GMP sources and take the median.** Individual GMP sites disagree, sometimes wildly (one site showed ₹38, three others ₹10 for the same SME). The median resists outliers; the spread tells you how much to trust it.
4. **The trend matters as much as the level.** A GMP that fell from ₹22 to ₹2 tells you demand is leaving. A GMP climbing toward its peak tells you demand is building.
5. **Subscription must be judged by stage.** 2x on Day 1 is strong; 2x on the final day is weak. QIBs usually bid only on the last day, so a low early QIB number is normal.
6. **Do not fill slots with weak IPOs.** If the user can apply to 2 but only 1 clears the bar, recommend 1. Recommending a weak IPO to "use the slot" costs money.
7. **Date-stamp everything** and state the timezone (IST). Weekend/holiday GMP is stale; say so.
8. **This is analysis, not investment advice.** Say once, briefly, that you are not a registered (SEBI) advisor. Do not repeat it in every paragraph.

---

## 2. Workflow overview

```
Step 1 Parse request  ->  Step 2 Resolve each IPO  ->  Step 3 Check timing/status
  -> Step 4 Collect data (multi-source)  ->  Step 5 Normalize
  -> Step 6 Score (rubric)  ->  Step 7 Overrides + confidence
  -> Step 8 Rank + pick  ->  Step 9 Write output  ->  Step 10 Self-check
```

If you can run Python, put the data into the JSON shape in `scripts/example_input.json` and run `python scripts/score_ipo.py input.json`. It implements Sections 6-8 exactly. If you cannot run code, do the arithmetic by hand using the tables below; they are the same rules.

---

## Step 1 - Parse the request

Extract:
- **The list of IPOs** (names or exchange symbols, e.g. `BLISPOLY`, `CRL`, `MAHACOAL`).
- **Max slots** - "I can only apply to two" → `max_slots = 2`. If not stated, rank all and mark which clear the bar.
- **Mode** - default is **flip** (sell on listing day). If the user explicitly wants a long-term hold, see Section 12; do not silently switch modes.
- **Today's date and time in IST** (needed for status and stage).

## Step 2 - Resolve each IPO's identity

Users often give exchange symbols that don't look like the company name (`BLISPOLY` = BLS Polymers, `CRL` = Carver Roboweld, `MAHACOAL` = Mahanadi Coalfields, `WATRANA` = Watrana Rentals, `MKSON` = M.K.Sons Fine Jewels).
- Search: `<SYMBOL> IPO <month> <year>` and check an IPO calendar (broker IPO pages and IPO trackers list symbol + company).
- Confirm the match by **open/close dates being current** (within ±2 weeks of today). An old IPO with a similar name is a wrong match.
- Record: full name, symbol, **board** (mainboard or SME), exchange (NSE/BSE; SME platforms are NSE Emerge / BSE SME), business in one line.
- If two plausible matches remain, ask the user which one (one short question) rather than guessing.

## Step 3 - Check timing and status

Record open date, close date, allotment date, listing date. Then:
- **CLOSED** - today is after the close date (or it is the close date and past the bank/UPI cutoff, usually ~5 PM). Report it for the record but the user cannot apply. Say this first.
- **UPCOMING / pre-open** - not open yet. Subscription does not exist yet; the verdict is **PROVISIONAL**.
- **OPEN** - note which **stage** it is in:
  - `day1` = first bidding day
  - `day2` = any day between first and last
  - `final` = last bidding day (or `closed` once bidding ended)
- Flag urgency: "closes TODAY/tomorrow", and the cutoff time.
- If today is Saturday/Sunday/market holiday, say GMP quotes are from the last trading session.

## Step 4 - Collect data

Collect these fields for each IPO. Use at least **3 independent GMP sources** fetched within the last 24 hours where possible.

| Field | Why it matters | Where |
|---|---|---|
| Price band (upper), lot size, min lots for retail | GMP %, ticket size | IPO tracker / RHP |
| GMP quotes from 3+ sites (₹) | Primary demand signal | IPO GMP trackers (e.g. investorgain, ipopremium, ipoji, ipomarket, ipowatch, chittorgarh) |
| GMP history (day-wise, oldest → newest) | Trend | GMP history tables on the same trackers |
| Subscription: overall, QIB, NII, Retail, and the stage/time of the reading | Second demand signal | NSE/BSE bid details (official), trackers |
| Anchor book: amount and names | Institutional conviction | Exchange filing / news |
| Issue size; fresh issue vs OFS split | Who gets the money; size dampens pop | RHP / tracker |
| Latest FY revenue, PAT and growth, RoNW, P/E (and peer median P/E) | Small bonus / tie-break | RHP, brokerage notes, trackers |
| Red flags: loss in latest FY, negative operating cash flow, heavy customer concentration | Small penalty / caveat | RHP / reviews |
| Sector theme: are recent IPOs in this sector listing well? | Small bonus | News on recent listings |

Search query patterns that work:
- `<Company> IPO GMP today`
- `<Company> IPO subscription status day <N>`
- `<Company> IPO anchor investors`
- `<Company> IPO review P/E RoNW financials`

Fetch full pages when snippets lack the GMP history table. If a source is clearly about a different IPO or a different year, discard it.

## Step 5 - Normalize

- **GMP (₹)** = median of the GMP quotes. With an even count, average the two middle values.
- **GMP %** = GMP ÷ upper price band × 100.
- **Spread** = (max quote − min quote) ÷ median. Ignore spread when max − min < ₹3 (tiny absolute gaps mean nothing).
- **Estimated listing price** = upper band + GMP.
- **Min application** = upper band × lot size × min lots.
- **Est. gain per min application at GMP** = GMP × lot size × min lots.
- **Fresh %** = fresh issue ÷ total issue × 100 (0 means pure OFS).

---

## 6. Scoring rubric (total ≈ 0-100)

**Score = GMP + Trend + Subscription + Anchor + Structure + Fundamentals**

### 6a. GMP level (0-40)

| GMP % of upper band | Points |
|---|---|
| ≥ 50% | 40 |
| 40 - <50% | 36 |
| 30 - <40% | 32 |
| 25 - <30% | 28 |
| 20 - <25% | 24 |
| 15 - <20% | 19 |
| 10 - <15% | 14 |
| 5 - <10% | 8 |
| 2 - <5% | 3 |
| < 2% (incl. 0 or negative) | 0 |

### 6b. GMP trend (-8 to +8)

Use the day-wise history (need ≥ 3 points; otherwise 0). Let `peak` = highest value, `current` = latest, `first` = oldest.

| Condition | Points | Label |
|---|---|---|
| current ≥ 0.9 × peak **and** current ≥ 1.2 × first | +8 | rising, at/near peak |
| current ≥ 0.9 × peak (otherwise) | +4 | stable near peak |
| 0.75 × peak ≤ current < 0.9 × peak | 0 | slightly off peak |
| 0.5 × peak ≤ current < 0.75 × peak | −5 | falling |
| current < 0.5 × peak | −8 | collapsed |
| peak ≤ 0 or < 3 data points | 0 | insufficient |

### 6c. Subscription (0-25), by stage

Use the **overall** multiple (times subscribed) from the latest reading.

| Overall (x) | Day 1 | Day 2 (middle) | Final day / closed |
|---|---|---|---|
| ≥ 50 | 25 | 25 | 25 |
| 20 - <50 | 25 | 25 | 22 |
| 10 - <20 | 25 | 21 | 17 |
| 5 - <10 | 22 | 17 | 12 |
| 2 - <5 | 17 | 12 | 7 |
| 1 - <2 | 12 | 7 | 3 |
| 0.5 - <1 | 8 | 4 | 0 |
| 0.2 - <0.5 | 4 | 1 | 0 |
| < 0.2 | 2 | 1 | 0 |

- **Final day / closed only:** QIB ≥ 10x → +3; QIB < 1x → −3. Clamp the component to 0-25.
- **Pre-open or no data:** 12 (neutral) and confidence becomes MEDIUM at best.

### 6d. Anchor book (0-7)

| Anchor | Points |
|---|---|
| Strong: ≥ ₹100 Cr anchor, or ≥ 2 top-tier institutions named (large domestic MFs, FIIs, insurers) | 7 |
| Present but smaller / unnamed | 4 |
| Unknown or not reported (common for SME) | 2 |
| Mainboard with no anchor or a weak/undersubscribed anchor book | 0 |

### 6e. Issue structure (-7 to +3)

| Fresh share of issue | Points |
|---|---|
| ≥ 70% fresh | +3 |
| 30 - <70% | 0 |
| < 30% (OFS-heavy) | −3 |
| 0% (pure OFS) | −5 |
| Unknown | 0 |

Additionally **−2 if issue size ≥ ₹5,000 Cr** (huge supply makes a big pop harder).

### 6f. Fundamentals & theme (-3 to +12)

Add each that applies:
- +3 latest-FY PAT grew ≥ 15% YoY
- +3 RoNW ≥ 15%
- +3 P/E ≤ peer median P/E (if no peer data: P/E ≤ 25 and positive)
- +3 hot theme: sector currently in demand (recent IPOs in the same sector listed at ≥ 15% gains, or strong sector news flow, e.g. power T&D, data centres/AI, defence, railways at times)
- −3 loss in latest FY or negative operating cash flow

Clamp to −3…+12. Unknown items get 0; never guess them.

---

## 7. Verdict, overrides and confidence

### 7a. Base verdict from score

| Score | Verdict | Meaning |
|---|---|---|
| ≥ 70 | **STRONG APPLY** | Clear listing-pop setup |
| 50-69 | **APPLY** | Good setup |
| 38-49 | **BORDERLINE** | Only if a slot is free; low conviction |
| 22-37 | **SKIP** | No edge |
| < 22 | **AVOID** | Weak or negative demand |

SKIP and AVOID both mean "don't apply". AVOID signals evidence of weak demand, not just a lack of edge.

### 7b. Hard overrides (apply in this order, after scoring)

1. **Negative GMP** → AVOID.
2. **GMP % < 5** → verdict cannot be better than SKIP.
3. **SME with GMP % < 15** → cannot be better than BORDERLINE (SME grey markets are thin and SME tickets are large, so the bar is higher).
4. **Final day/closed and overall subscription < 1x** → AVOID.
5. **Confidence LOW** → drop one level (STRONG APPLY→APPLY→BORDERLINE→SKIP). SKIP/AVOID don't drop further.
6. **Window closed** → show CLOSED (and what it would have been).
7. **Pre-open** → append "(PROVISIONAL)" and say what would confirm it (Day-2/final subscription).

### 7c. Confidence

Start at HIGH and take the worst that applies:
- Fewer than 3 GMP sources → MEDIUM
- Spread 25-50% → MEDIUM; spread > 50% → LOW
- Subscription missing or pre-open → MEDIUM
- Data older than 24h (other than weekend staleness, which you just mention) → MEDIUM

---

## 8. Rank and pick

1. Sort by verdict level, then score. Ties: higher subscription points, then higher trend points, then smaller min application.
2. CLOSED and INSUFFICIENT DATA go to the bottom.
3. **Picks** = the top `max_slots` IPOs whose verdict is STRONG APPLY, APPLY or BORDERLINE. If a pick is BORDERLINE, say it is low conviction. If none qualify, say "none - skip this batch." Never promote a SKIP to fill a slot.

---

## 9. Output format

Write for someone taking notes: bullets, short lines, no padding. Use this template.

```
[1 line: what's open, closes when, list dates; urgency first if any IPO closes today/tomorrow; note weekend staleness]
[If any IPO is CLOSED, say so up front]

**Ranked best → worst for a listing-day flip:**

**1. <Company> (<SYMBOL>) — <VERDICT> [(PROVISIONAL)]**
- <Board>; <one-line business>
- Price ₹<low>–<high>, lot <n>, min ₹<amount> | closes <date>, lists <date>
- **GMP ₹<range> (~<median %>)** — <trend label, e.g. "rising from ₹22 to ₹65">
- **Subscription <x>x** (<stage>; QIB/NII/Retail if known)
- <Anchor / structure / fundamentals points that moved the score>
- Score <S>/100 = GMP <g> + Trend <t> + Subs <s> + Anchor <a> + Structure <st> + Fundamentals <f>; confidence <HIGH/MEDIUM/LOW>
- <One-line reasoning in plain words>

[repeat for each IPO]

**Bottom line: <Apply to X (and Y)>. <Skip …>.**

**Before you act:**
- Recheck GMP and final-day subscription (especially QIB) before applying
- Recheck GMP on listing morning before selling
- [Any IPO-specific caveat: SME lottery, GMP source conflict, falling trend]

Sources: [Title](URL), …
_Analysis, not investment advice; I'm not a SEBI-registered advisor._
```

Keep the per-IPO block to ~6-8 bullets. Put sources at the end. Paraphrase sources; do not paste their text.

---

## 10. No web access? (fallback for any model)

If you cannot browse, say so plainly and **do not invent GMP or subscription numbers**. Ask the user to paste this for each IPO (they can copy it from any IPO tracker), then score it:

```
IPO name / symbol:
Board (mainboard / SME):
Price band: ₹___ – ₹___   Lot size: ___   Min lots for retail: ___
Open / Close / Listing dates:
GMP quotes from 3 sites (₹): ___, ___, ___
GMP history (oldest → newest, ₹): ___
Subscription: overall ___x, QIB ___x, NII ___x, Retail ___x  (as of day ___ / time ___)
Anchor: amount ₹___ Cr, notable names: ___
Issue size ₹___ Cr; fresh ₹___ Cr; OFS ₹___ Cr
Latest FY: PAT growth ___%, RoNW ___%, P/E ___ (peer median ___)
Loss or negative operating cash flow? yes/no
Sector hot right now? yes/no
```

---

## 11. Practical playbook to include when relevant

**Applying**
- Mainboard retail: apply **1 lot at cut-off price**. When retail is oversubscribed, allotment is a lottery for the minimum lot, so extra lots don't raise your odds (they only tie up money).
- One application per PAN; duplicate PANs are rejected.
- Approve the UPI mandate before the cutoff on the closing day (usually ~5 PM).
- SME: retail usually needs a minimum 2-lot application (often ₹1-3 lakh). Allotment is a lottery when oversubscribed.

**Listing day**
- Recheck GMP the evening before and the morning of listing.
- Price is discovered in a special pre-open session; normal trading starts after it. Exchanges also apply special listing-day price limits (SME listings have extra caps). Check the exchange rules rather than assuming.
- The user's plan is to sell on listing day; if the stock opens far below the GMP-implied price, flag it, but the decision to hold or sell is theirs.

---

## 12. Guardrails

- **Don't fabricate.** Missing data → say "not found" and score it 0 / neutral per the rubric. Never fill a gap from memory.
- **Copyright:** summarize sources in your own words; at most one short quote (under 15 words) per source.
- **No stock tips outside IPOs.** If asked for "cheapest stocks with highest upside" or "multibaggers", decline the list, explain why (low price ≠ cheap; upside isn't knowable; pump-and-dump risk), and offer to analyze a specific stock, sector or screener instead.
- **Long-term mode** (only if the user asks to hold): lead with valuation vs peers, earnings quality, debt, cash flow, promoter holding and use of proceeds; GMP becomes a minor input. Label the output "long-term view", not a flip verdict.
- **Tone:** direct and honest. If a batch is all weak, say "skip this batch" plainly.

---

## 13. Calibration cases (historical, Aug-Nov 2026 - NOT current data)

Use these to check you are applying the rubric correctly.

| IPO | Key inputs | Score | Verdict |
|---|---|---|---|
| Lumino Industries (mainboard) | GMP ₹53 on ₹82 (65%), rising; 4.3x day 2; strong MF anchors; 71% fresh; RoNW 25%, P/E 15.6, hot theme | 79 | STRONG APPLY |
| BLS Polymers (mainboard) | GMP ₹44 on ₹150 (29%), rising; 25.7x day 2; 100% fresh; hot theme | 69 | APPLY |
| ESDS Software (mainboard) | GMP ₹357 on ₹429 (83%), stable near peak; 2.2x day 1; 100% fresh; hot theme | 69 | APPLY |
| Watrana Rentals (SME) | GMP ₹65 on ₹245 (27%), rising; 12x day 2; 95% fresh; sources ₹45-67 → MEDIUM | 62 | APPLY |
| ENS Enterprises (SME) | GMP ₹0; 0.63x day 2; RoNW 59%, P/E 15 | 12 | AVOID (great business, no demand) |
| SFC Environmental (mainboard) | GMP ₹17 on ₹330 (5%), fell from ₹32; 0.14x day 2; 22% fresh | 3 | AVOID |
| Mahanadi Coalfields (mainboard) | GMP ₹2 on ₹136 (1.5%), collapsed from ₹22; 0.38x day 2; 100% OFS, ₹8,981 Cr | −10 | AVOID |

Worked example (BLS Polymers): GMP median of [36, 47, 44, 46, 40] = 44 → 44/150 = 29.3% → **28**. History 18→46, current 46 ≥ 0.9×46 and ≥ 1.2×18 → **+8**. 25.69x on day 2 → **25**. Anchor unknown → **2**. 100% fresh → **+3**. Hot theme → **+3**. Total **69 → APPLY**.

---

## 14. Self-check before sending

- [ ] Every IPO resolved to the right company with current dates
- [ ] CLOSED / closes-today flagged at the top
- [ ] GMP is a median of ≥ 3 dated sources (or confidence lowered)
- [ ] Subscription judged by its stage; QIB rule only on final day
- [ ] Score breakdown adds up; overrides applied in order
- [ ] Picks respect max slots and exclude SKIP/AVOID
- [ ] Recheck-GMP reminders included; sources listed; one-line not-advice note
- [ ] No numbers from memory; no long quotes
