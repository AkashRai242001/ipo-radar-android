package com.iporadar.app.domain

enum class Verdict(val label: String, val rankOrder: Int, val isPositive: Boolean) {
    STRONG_APPLY("STRONG APPLY", 5, true),
    APPLY("APPLY", 4, true),
    BORDERLINE("BORDERLINE", 3, true),
    SKIP("SKIP", 2, false),
    AVOID("AVOID", 1, false),
    CLOSED("CLOSED", 0, false);

    fun dropOneLevel(): Verdict = when (this) {
        STRONG_APPLY -> APPLY
        APPLY -> BORDERLINE
        BORDERLINE -> SKIP
        SKIP -> SKIP
        AVOID -> AVOID
        CLOSED -> CLOSED
    }

    fun capAt(maxVerdict: Verdict): Verdict =
        if (this.rankOrder > maxVerdict.rankOrder) maxVerdict else this
}

enum class Confidence(val label: String) {
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    LOW("LOW");

    fun worseOf(other: Confidence): Confidence =
        if (this.ordinal >= other.ordinal) this else other
}

enum class BiddingStage(val key: String, val displayLabel: String) {
    UPCOMING("upcoming", "Upcoming (Pre-open)"),
    DAY1("day1", "Day 1"),
    DAY2("day2", "Day 2 (Middle)"),
    FINAL("final", "Final Day"),
    CLOSED("closed", "Closed");

    companion object {
        fun fromRaw(raw: String?): BiddingStage {
            val v = raw?.trim()?.lowercase() ?: return UPCOMING
            return when {
                v.contains("closed") -> CLOSED
                v.contains("final") || v.contains("day 3") || v.contains("day3") || v.contains("last") -> FINAL
                v.contains("day 2") || v.contains("day2") || v.contains("mid") -> DAY2
                v.contains("day 1") || v.contains("day1") || v.contains("first") -> DAY1
                else -> UPCOMING
            }
        }
    }
}

enum class AnchorStrength(val points: Int, val displayLabel: String) {
    STRONG(7, "Strong (>= ₹100 Cr or >= 2 top institutions)"),
    SMALL(4, "Present (smaller / unnamed)"),
    UNKNOWN(2, "Unknown / not reported"),
    WEAK_OR_NONE(0, "Weak / no anchor (mainboard)");

    companion object {
        fun fromRaw(raw: String?): AnchorStrength {
            val v = raw?.trim()?.lowercase() ?: return UNKNOWN
            return when {
                v == "strong" -> STRONG
                v == "small" || v == "present" || v == "moderate" -> SMALL
                v == "none" || v == "weak" || v == "weak_or_none" || v == "undersubscribed" -> WEAK_OR_NONE
                else -> UNKNOWN
            }
        }
    }
}

enum class ScanFrequency(
    val id: String,
    val label: String,
    val slotsIst: List<Pair<Int, Int>>,
    val description: String
) {
    TWICE("twice", "2x / day", listOf(10 to 30, 14 to 30), "10:30 AM & 2:30 PM IST (Mon–Fri)"),
    THREE_TIMES("three", "3x / day", listOf(10 to 30, 12 to 30, 14 to 30), "10:30 AM, 12:30 PM & 2:30 PM IST (Mon–Fri)"),
    HOURLY("hourly", "Hourly", listOf(10 to 30, 11 to 30, 12 to 30, 13 to 30, 14 to 30), "Every hour 10:30 AM–2:30 PM IST (Mon–Fri)");

    companion object {
        fun fromId(id: String?): ScanFrequency =
            entries.firstOrNull { it.id == id } ?: THREE_TIMES
    }
}

data class GmpQuote(
    val source: String,
    val gmpRs: Double,
    val url: String = "",
    val asOf: String = ""
)

data class GmpHistoryPoint(
    val date: String,
    val gmpRs: Double
)

data class SourceLink(
    val title: String,
    val url: String
)

data class IpoRawInput(
    val name: String,
    val symbol: String,
    val board: String, // "mainboard" or "sme"
    val exchange: String,
    val businessSummary: String,
    val openDate: String,
    val closeDate: String,
    val allotmentDate: String,
    val listingDate: String,
    val stage: BiddingStage,
    val priceLow: Double?,
    val priceHigh: Double,
    val lotSize: Int,
    val minLotsRetail: Int = 1,
    val gmpQuotes: List<GmpQuote>,
    val gmpHistory: List<GmpHistoryPoint>,
    val subOverall: Double?,
    val subQib: Double?,
    val subNii: Double?,
    val subRetail: Double?,
    val subAsOf: String = "",
    val anchorStrength: AnchorStrength = AnchorStrength.UNKNOWN,
    val anchorAmountCr: Double? = null,
    val anchorNames: String = "",
    val issueSizeCr: Double? = null,
    val freshIssueCr: Double? = null,
    val ofsCr: Double? = null,
    val patGrowthPct: Double? = null,
    val ronwPct: Double? = null,
    val peRatio: Double? = null,
    val peerMedianPe: Double? = null,
    val lossOrNegativeOcf: Boolean = false,
    val hotTheme: Boolean = false,
    val redFlagsNote: String = "",
    val dataOlderThan24h: Boolean = false,
    val weekendStale: Boolean = false,
    val sources: List<SourceLink> = emptyList(),
    val isSample: Boolean = false
)

data class ScoreBreakdown(
    val gmpPoints: Int,
    val trendPoints: Int,
    val trendLabel: String,
    val subscriptionPoints: Int,
    val anchorPoints: Int,
    val structurePoints: Int,
    val fundamentalsPoints: Int,
    val totalScore: Int
)

data class ScoredIpo(
    val id: String,
    val input: IpoRawInput,
    val medianGmpRs: Double,
    val gmpPercent: Double,
    val gmpMinRs: Double,
    val gmpMaxRs: Double,
    val gmpSpreadPct: Double,
    val estimatedListingPrice: Double,
    val minApplicationRs: Double,
    val estGainPerMinAppRs: Double,
    val freshPct: Double?,
    val breakdown: ScoreBreakdown,
    val baseVerdict: Verdict,
    val finalVerdict: Verdict,
    val wouldHaveBeenVerdict: Verdict,
    val isProvisional: Boolean,
    val confidence: Confidence,
    val confidenceReasons: List<String>,
    val overrideReasons: List<String>,
    val headlineReason: String,
    val whyBullets: List<String>,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isSme: Boolean get() = input.board.trim().equals("sme", ignoreCase = true)
    val isMainboard: Boolean get() = !isSme
    val displayVerdict: String
        get() = buildString {
            append(finalVerdict.label)
            if (isProvisional && finalVerdict != Verdict.CLOSED) {
                append(" (PROVISIONAL)")
            }
        }
}

data class ScanSettings(
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val customModel: String = "",
    val usePaidSearchGrounding: Boolean = false,
    val autoScanEnabled: Boolean = true,
    val scanFrequency: ScanFrequency = ScanFrequency.THREE_TIMES,
    val includeSme: Boolean = false,
    val notifyAllVerdicts: Boolean = true,
    val maxSlots: Int = 2
) {
    val activeModel: String
        get() = customModel.trim().ifEmpty { geminiModel }

    val hasApiKey: Boolean
        get() = geminiApiKey.trim().length > 10

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-helium"
        val PRESET_MODELS = listOf(
            "gemini-helium" to "Gemini Helium (FREE tier · 20 scans/day · Recommended)",
            "gemini-2.5-flash" to "Gemini 2.5 Flash (Free / Low-cost · Fast)",
            "gemini-3.1-pro-preview" to "Gemini 3.1 Pro (Paid tier · Best deep research)",
            "gemini-4-hydrogen" to "Gemini 4 Hydrogen (Fast · General purpose)",
            "gemini-4-carbon" to "Gemini 4 Carbon (Paid tier · Strongest reasoning)",
            "gemini-4-neon" to "Gemini 4 Neon (Paid tier · Balanced)"
        )
    }
}
