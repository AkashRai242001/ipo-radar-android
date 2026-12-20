# Reference Rubric Summary

This app's `IpoScorer.kt` deterministically implements the attached `ipo-listing-flip-analyzer` skill:
- **6a. GMP Level (0–40):** median of fetched GMP sources ÷ upper price band.
- **6b. GMP Trend (-8 to +8):** day-wise history (≥ 3 points).
- **6c. Subscription (0–25):** stage-adjusted (`day1`, `day2`, `final/closed`), with final-day QIB `>= 10x (+3)` / `< 1x (-3)`.
- **6d. Anchor Book (0–7):** strong (`7`), small (`4`), unknown (`2`), weak/none mainboard (`0`).
- **6e. Issue Structure (-7 to +3):** fresh share %, plus `-2` if issue size `>= ₹5,000 Cr`.
- **6f. Fundamentals & Theme (-3 to +12):** PAT growth `>= 15%`, RoNW `>= 15%`, valuation vs peer / `<= 25`, hot theme, loss/neg OCF penalty.
- **7b. Hard Overrides (in exact order):**
  1. Negative GMP → `AVOID`
  2. GMP % `< 5%` → cap at `SKIP`
  3. SME with GMP % `< 15%` → cap at `BORDERLINE`
  4. Final day/closed and overall subscription `< 1x` → `AVOID`
  5. Confidence `LOW` → drop one level
  6. Window `CLOSED` → `CLOSED` (retains what verdict would have been)
  7. Pre-open → appends `(PROVISIONAL)`

Verified against all 7 calibration cases in `app/src/test/java/com/iporadar/app/IpoScorerTest.kt`.
