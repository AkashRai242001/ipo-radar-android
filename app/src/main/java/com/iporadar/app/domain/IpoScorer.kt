package com.iporadar.app.domain

import kotlin.math.abs
import kotlin.math.roundToInt

object IpoScorer {

    fun buildId(symbol: String, name: String, openDate: String): String {
        val cleanSym = symbol.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val cleanName = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val cleanDate = openDate.trim().replace(Regex("[^0-9A-Za-z-]"), "")
        val base = cleanSym.ifEmpty { cleanName.take(24) }
        return if (cleanDate.isNotEmpty()) "${base}_$cleanDate" else base
    }

    fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }

    fun score(input: IpoRawInput, nowEpochMs: Long = System.currentTimeMillis()): ScoredIpo {
        val id = buildId(input.symbol, input.name, input.openDate)
        val quotes = input.gmpQuotes.map { it.gmpRs }
        val medianGmp = median(quotes)
        val minGmp = quotes.minOrNull() ?: 0.0
        val maxGmp = quotes.maxOrNull() ?: 0.0

        val gmpPct = if (input.priceHigh > 0.0) (medianGmp / input.priceHigh) * 100.0 else 0.0
        val gap = maxGmp - minGmp
        val spreadPct = if (gap < 3.0 || abs(medianGmp) < 0.0001) {
            0.0
        } else {
            (gap / abs(medianGmp)) * 100.0
        }

        val estListingPrice = input.priceHigh + medianGmp
        val minApp = input.priceHigh * input.lotSize * input.minLotsRetail
        val estGain = medianGmp * input.lotSize * input.minLotsRetail

        val freshPct = computeFreshPct(input)

        // 6a. GMP level (0-40)
        val gmpPts = when {
            gmpPct >= 50.0 -> 40
            gmpPct >= 40.0 -> 36
            gmpPct >= 30.0 -> 32
            gmpPct >= 25.0 -> 28
            gmpPct >= 20.0 -> 24
            gmpPct >= 15.0 -> 19
            gmpPct >= 10.0 -> 14
            gmpPct >= 5.0 -> 8
            gmpPct >= 2.0 -> 3
            else -> 0
        }

        // 6b. GMP trend (-8 to +8)
        val (trendPts, trendLabel) = computeTrend(input.gmpHistory)

        // 6c. Subscription (0-25), by stage
        val subPts = computeSubscriptionPoints(input.stage, input.subOverall, input.subQib)

        // 6d. Anchor book (0-7)
        val anchorPts = input.anchorStrength.points

        // 6e. Issue structure (-7 to +3)
        var structurePts = when {
            freshPct == null -> 0
            freshPct >= 70.0 -> 3
            freshPct >= 30.0 -> 0
            freshPct > 0.0 -> -3
            else -> -5
        }
        if (input.issueSizeCr != null && input.issueSizeCr >= 5000.0) {
            structurePts -= 2
        }

        // 6f. Fundamentals & theme (-3 to +12)
        var fundPts = 0
        if (input.patGrowthPct != null && input.patGrowthPct >= 15.0) fundPts += 3
        if (input.ronwPct != null && input.ronwPct >= 15.0) fundPts += 3
        val valuationAttractive = when {
            input.peRatio != null && input.peRatio > 0.0 && input.peerMedianPe != null ->
                input.peRatio <= input.peerMedianPe
            input.peRatio != null && input.peRatio > 0.0 ->
                input.peRatio <= 25.0
            else -> false
        }
        if (valuationAttractive) fundPts += 3
        if (input.hotTheme) fundPts += 3
        if (input.lossOrNegativeOcf) fundPts -= 3
        fundPts = fundPts.coerceIn(-3, 12)

        // Total is NOT clamped at 0 so negative demand scores (e.g., -10) stay exact.
        val total = gmpPts + trendPts + subPts + anchorPts + structurePts + fundPts

        // 7a. Base verdict
        val baseVerdict = when {
            total >= 70 -> Verdict.STRONG_APPLY
            total >= 50 -> Verdict.APPLY
            total >= 38 -> Verdict.BORDERLINE
            total >= 22 -> Verdict.SKIP
            else -> Verdict.AVOID
        }

        // 7c. Confidence
        var confidence = Confidence.HIGH
        val confReasons = mutableListOf<String>()
        if (input.gmpQuotes.size < 3) {
            confidence = confidence.worseOf(Confidence.MEDIUM)
            confReasons += "Only ${input.gmpQuotes.size} GMP source(s) found (< 3 recommended)"
        }
        if (spreadPct > 50.0) {
            confidence = confidence.worseOf(Confidence.LOW)
            confReasons += "Wide GMP source spread (${spreadPct.roundToInt()}% > 50%)"
        } else if (spreadPct >= 25.0) {
            confidence = confidence.worseOf(Confidence.MEDIUM)
            confReasons += "Moderate GMP source spread (${spreadPct.roundToInt()}%)"
        }
        if (input.stage == BiddingStage.UPCOMING || input.subOverall == null) {
            confidence = confidence.worseOf(Confidence.MEDIUM)
            confReasons += "Subscription data not yet available (pre-open or missing)"
        }
        if (input.dataOlderThan24h && !input.weekendStale) {
            confidence = confidence.worseOf(Confidence.MEDIUM)
            confReasons += "Data older than 24 hours"
        }

        // 7b. Hard overrides (strictly in rubric order)
        var verdict = baseVerdict
        val overrides = mutableListOf<String>()
        val isSme = input.board.trim().equals("sme", ignoreCase = true)

        if (quotes.isNotEmpty() && medianGmp < 0.0) {
            verdict = Verdict.AVOID
            overrides += "Negative GMP (₹${fmtNum(medianGmp)}) forces AVOID"
        }
        if (gmpPct < 5.0 && verdict.rankOrder > Verdict.SKIP.rankOrder) {
            verdict = verdict.capAt(Verdict.SKIP)
            overrides += "GMP ${fmtPct(gmpPct)} is below 5% — capped at SKIP"
        }
        if (isSme && gmpPct < 15.0 && verdict.rankOrder > Verdict.BORDERLINE.rankOrder) {
            verdict = verdict.capAt(Verdict.BORDERLINE)
            overrides += "SME IPO with GMP ${fmtPct(gmpPct)} (< 15%) — capped at BORDERLINE"
        }
        if ((input.stage == BiddingStage.FINAL || input.stage == BiddingStage.CLOSED) &&
            input.subOverall != null && input.subOverall < 1.0
        ) {
            verdict = Verdict.AVOID
            overrides += "Final-day overall subscription (${fmtNum(input.subOverall)}x < 1x) forces AVOID"
        }
        if (confidence == Confidence.LOW) {
            val dropped = verdict.dropOneLevel()
            if (dropped != verdict) {
                overrides += "Confidence LOW — downgraded from ${verdict.label} to ${dropped.label}"
                verdict = dropped
            }
        }

        val wouldHaveBeen = verdict
        var isProvisional = false
        val finalVerdict = when (input.stage) {
            BiddingStage.CLOSED -> {
                overrides += "Bidding window CLOSED (score would have been ${wouldHaveBeen.label})"
                Verdict.CLOSED
            }
            BiddingStage.UPCOMING -> {
                isProvisional = true
                verdict
            }
            else -> verdict
        }

        val breakdown = ScoreBreakdown(
            gmpPoints = gmpPts,
            trendPoints = trendPts,
            trendLabel = trendLabel,
            subscriptionPoints = subPts,
            anchorPoints = anchorPts,
            structurePoints = structurePts,
            fundamentalsPoints = fundPts,
            totalScore = total
        )

        val (headline, bullets) = buildExplanation(
            input = input,
            medianGmp = medianGmp,
            gmpPct = gmpPct,
            spreadPct = spreadPct,
            freshPct = freshPct,
            breakdown = breakdown,
            finalVerdict = finalVerdict,
            wouldHaveBeen = wouldHaveBeen,
            isProvisional = isProvisional,
            overrides = overrides
        )

        return ScoredIpo(
            id = id,
            input = input,
            medianGmpRs = medianGmp,
            gmpPercent = gmpPct,
            gmpMinRs = minGmp,
            gmpMaxRs = maxGmp,
            gmpSpreadPct = spreadPct,
            estimatedListingPrice = estListingPrice,
            minApplicationRs = minApp,
            estGainPerMinAppRs = estGain,
            freshPct = freshPct,
            breakdown = breakdown,
            baseVerdict = baseVerdict,
            finalVerdict = finalVerdict,
            wouldHaveBeenVerdict = wouldHaveBeen,
            isProvisional = isProvisional,
            confidence = confidence,
            confidenceReasons = confReasons,
            overrideReasons = overrides,
            headlineReason = headline,
            whyBullets = bullets,
            updatedAtEpochMs = nowEpochMs
        )
    }

    private fun computeFreshPct(input: IpoRawInput): Double? {
        val total = input.issueSizeCr
        val fresh = input.freshIssueCr
        val ofs = input.ofsCr
        return when {
            total != null && total > 0.0 && fresh != null -> (fresh / total) * 100.0
            total != null && total > 0.0 && ofs != null -> ((total - ofs).coerceAtLeast(0.0) / total) * 100.0
            fresh != null && ofs != null && (fresh + ofs) > 0.0 -> (fresh / (fresh + ofs)) * 100.0
            else -> null
        }
    }

    private fun computeTrend(history: List<GmpHistoryPoint>): Pair<Int, String> {
        if (history.size < 3) return 0 to "insufficient (< 3 pts)"
        val peak = history.maxOf { it.gmpRs }
        if (peak <= 0.0) return 0 to "insufficient (no positive peak)"
        val first = history.first().gmpRs
        val current = history.last().gmpRs
        return when {
            current >= 0.9 * peak && first > 0.0 && current >= 1.2 * first ->
                8 to "rising from ₹${fmtNum(first)} to ₹${fmtNum(current)}"
            current >= 0.9 * peak ->
                4 to "stable near peak ₹${fmtNum(peak)}"
            current >= 0.75 * peak ->
                0 to "slightly off peak (₹${fmtNum(current)} vs ₹${fmtNum(peak)})"
            current >= 0.5 * peak ->
                -5 to "falling from ₹${fmtNum(peak)} to ₹${fmtNum(current)}"
            else ->
                -8 to "collapsed from ₹${fmtNum(peak)} to ₹${fmtNum(current)}"
        }
    }

    private fun computeSubscriptionPoints(
        stage: BiddingStage,
        overall: Double?,
        qib: Double?
    ): Int {
        if (stage == BiddingStage.UPCOMING || overall == null) return 12
        val base = when (stage) {
            BiddingStage.DAY1 -> when {
                overall >= 10.0 -> 25
                overall >= 5.0 -> 22
                overall >= 2.0 -> 17
                overall >= 1.0 -> 12
                overall >= 0.5 -> 8
                overall >= 0.2 -> 4
                else -> 2
            }
            BiddingStage.DAY2 -> when {
                overall >= 20.0 -> 25
                overall >= 10.0 -> 21
                overall >= 5.0 -> 17
                overall >= 2.0 -> 12
                overall >= 1.0 -> 7
                overall >= 0.5 -> 4
                else -> 1
            }
            BiddingStage.FINAL, BiddingStage.CLOSED -> when {
                overall >= 50.0 -> 25
                overall >= 20.0 -> 22
                overall >= 10.0 -> 17
                overall >= 5.0 -> 12
                overall >= 2.0 -> 7
                overall >= 1.0 -> 3
                else -> 0
            }
            BiddingStage.UPCOMING -> 12
        }

        if ((stage == BiddingStage.FINAL || stage == BiddingStage.CLOSED) && qib != null) {
            val adj = when {
                qib >= 10.0 -> 3
                qib < 1.0 -> -3
                else -> 0
            }
            return (base + adj).coerceIn(0, 25)
        }
        return base
    }

    private fun buildExplanation(
        input: IpoRawInput,
        medianGmp: Double,
        gmpPct: Double,
        spreadPct: Double,
        freshPct: Double?,
        breakdown: ScoreBreakdown,
        finalVerdict: Verdict,
        wouldHaveBeen: Verdict,
        isProvisional: Boolean,
        overrides: List<String>
    ): Pair<String, List<String>> {
        val bullets = mutableListOf<String>()

        if (finalVerdict == Verdict.SKIP || finalVerdict == Verdict.AVOID ||
            (finalVerdict == Verdict.CLOSED && !wouldHaveBeen.isPositive)
        ) {
            if (medianGmp < 0.0) {
                bullets += "Grey market is negative (₹${fmtNum(medianGmp)}, ${fmtPct(gmpPct)}), pointing to discount listing risk."
            } else if (gmpPct < 5.0) {
                bullets += "Very thin grey-market demand: median GMP ₹${fmtNum(medianGmp)} (${fmtPct(gmpPct)}), well below the 5% minimum bar."
            } else if (gmpPct < 15.0) {
                bullets += "Modest GMP of ₹${fmtNum(medianGmp)} (${fmtPct(gmpPct)}) leaves little cushion if market sentiment dips."
            }
            if (breakdown.trendPoints <= -5) {
                bullets += "Demand is fading — GMP is ${breakdown.trendLabel}."
            }
            if (input.subOverall != null && input.stage != BiddingStage.UPCOMING) {
                val weakSub = when (input.stage) {
                    BiddingStage.DAY1 -> input.subOverall < 1.0
                    BiddingStage.DAY2 -> input.subOverall < 2.0
                    else -> input.subOverall < 5.0
                }
                if (weakSub) {
                    bullets += "Weak subscription for ${input.stage.displayLabel}: ${fmtNum(input.subOverall)}x overall" +
                        (input.subQib?.let { " (QIB ${fmtNum(it)}x)" } ?: "") + "."
                }
            }
            if (freshPct != null && freshPct < 30.0) {
                bullets += "OFS-heavy structure (${freshPct.roundToInt()}% fresh) means existing holders are mostly cashing out."
            }
            if (input.issueSizeCr != null && input.issueSizeCr >= 5000.0) {
                bullets += "Large issue size (₹${fmtNum(input.issueSizeCr)} Cr) creates heavy supply on listing day."
            }
            if (input.lossOrNegativeOcf) {
                bullets += "Financial flag: loss in latest FY or negative operating cash flow."
            }
            if (input.redFlagsNote.isNotBlank()) {
                bullets += "Red flag: ${input.redFlagsNote.trim()}"
            }
            if (bullets.isEmpty()) {
                bullets += "Composite flip score (${breakdown.totalScore}/100) sits below the 38-point minimum threshold."
            }
        } else {
            bullets += "Median GMP ₹${fmtNum(medianGmp)} (${fmtPct(gmpPct)}) implies ~₹${fmtNum(input.priceHigh + medianGmp)} listing price (${breakdown.trendLabel})."
            if (input.subOverall != null) {
                bullets += "Subscription at ${fmtNum(input.subOverall)}x (${input.stage.displayLabel})" +
                    (input.subQib?.let { ", QIB ${fmtNum(it)}x" } ?: "") + "."
            } else if (isProvisional) {
                bullets += "Pre-open provisional rating — confirm on Day 2 / Final Day subscription before bidding."
            }
            if (freshPct != null && freshPct >= 70.0) {
                bullets += "Strong issue structure: ${freshPct.roundToInt()}% fresh issue."
            } else if (freshPct != null && freshPct < 30.0) {
                bullets += "Watch out: OFS-heavy (${freshPct.roundToInt()}% fresh) can cap listing pop."
            }
            if (input.anchorStrength == AnchorStrength.STRONG) {
                val anchorInfo = input.anchorAmountCr?.let { "₹${fmtNum(it)} Cr" } ?: "strong book"
                bullets += "Strong anchor backing ($anchorInfo)."
            }
            if (spreadPct >= 25.0) {
                bullets += "Caution: GMP tracker quotes diverge (${spreadPct.roundToInt()}% spread)."
            }
            if (input.lossOrNegativeOcf || input.redFlagsNote.isNotBlank()) {
                bullets += "Risk note: ${input.redFlagsNote.ifBlank { "loss or negative operating cash flow in latest FY" }}."
            }
        }

        overrides.forEach { reason ->
            if (bullets.none { it.contains(reason.take(18)) }) {
                bullets += "Rule override: $reason."
            }
        }

        val headline = when (finalVerdict) {
            Verdict.STRONG_APPLY -> "GMP ${fmtPct(gmpPct)} (${breakdown.trendLabel}) · Score ${breakdown.totalScore}/100"
            Verdict.APPLY -> "GMP ${fmtPct(gmpPct)} · ${input.subOverall?.let { "${fmtNum(it)}x ${input.stage.displayLabel}" } ?: input.stage.displayLabel} · ${breakdown.totalScore}/100"
            Verdict.BORDERLINE -> "Low conviction: GMP ${fmtPct(gmpPct)} · Score ${breakdown.totalScore}/100"
            Verdict.SKIP -> bullets.first()
            Verdict.AVOID -> bullets.first()
            Verdict.CLOSED -> "Window closed (would have been ${wouldHaveBeen.label}, ${breakdown.totalScore}/100)"
        }

        return headline to bullets
    }

    fun rank(items: List<ScoredIpo>): List<ScoredIpo> = items.sortedWith(
        compareBy<ScoredIpo> { if (it.finalVerdict == Verdict.CLOSED) 1 else 0 }
            .thenByDescending { it.finalVerdict.rankOrder }
            .thenByDescending { it.breakdown.totalScore }
            .thenByDescending { it.breakdown.subscriptionPoints }
            .thenByDescending { it.breakdown.trendPoints }
            .thenBy { it.minApplicationRs }
    )

    fun fmtPct(v: Double): String = "${String.format(java.util.Locale.US, "%.1f", v)}%"

    fun fmtNum(v: Double): String {
        return if (abs(v - v.roundToInt()) < 0.05) {
            v.roundToInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", v)
        }
    }
}
