package com.iporadar.app

import com.iporadar.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IpoScorerTest {

    @Test
    fun calibration_luminoIndustries_strongApply79() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "Lumino Industries",
                symbol = "LUMINO",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Power T&D",
                openDate = "2026-09-01",
                closeDate = "2026-09-03",
                allotmentDate = "2026-09-04",
                listingDate = "2026-09-08",
                stage = BiddingStage.DAY2,
                priceLow = 78.0,
                priceHigh = 82.0,
                lotSize = 180,
                gmpQuotes = listOf(
                    GmpQuote("S1", 52.0),
                    GmpQuote("S2", 53.0),
                    GmpQuote("S3", 54.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 30.0),
                    GmpHistoryPoint("D-1", 44.0),
                    GmpHistoryPoint("D2", 53.0)
                ),
                subOverall = 4.3,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.STRONG,
                issueSizeCr = 1000.0,
                freshIssueCr = 710.0,
                ofsCr = 290.0,
                ronwPct = 25.0,
                peRatio = 15.6,
                hotTheme = true
            )
        )
        assertEquals(79, scored.breakdown.totalScore)
        assertEquals(Verdict.STRONG_APPLY, scored.finalVerdict)
    }

    @Test
    fun calibration_blsPolymers_apply69() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "BLS Polymers",
                symbol = "BLISPOLY",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Polymers",
                openDate = "2026-09-10",
                closeDate = "2026-09-12",
                allotmentDate = "2026-09-13",
                listingDate = "2026-09-16",
                stage = BiddingStage.DAY2,
                priceLow = 142.0,
                priceHigh = 150.0,
                lotSize = 100,
                gmpQuotes = listOf(
                    GmpQuote("S1", 36.0),
                    GmpQuote("S2", 47.0),
                    GmpQuote("S3", 44.0),
                    GmpQuote("S4", 46.0),
                    GmpQuote("S5", 40.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 18.0),
                    GmpHistoryPoint("D-1", 32.0),
                    GmpHistoryPoint("D2", 46.0)
                ),
                subOverall = 25.69,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.UNKNOWN,
                issueSizeCr = 500.0,
                freshIssueCr = 500.0,
                ofsCr = 0.0,
                hotTheme = true
            )
        )
        assertEquals(44.0, scored.medianGmpRs, 0.01)
        assertEquals(69, scored.breakdown.totalScore)
        assertEquals(Verdict.APPLY, scored.finalVerdict)
    }

    @Test
    fun calibration_esdsSoftware_apply69() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "ESDS Software",
                symbol = "ESDS",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Cloud & data centers",
                openDate = "2026-09-15",
                closeDate = "2026-09-17",
                allotmentDate = "2026-09-18",
                listingDate = "2026-09-21",
                stage = BiddingStage.DAY1,
                priceLow = 408.0,
                priceHigh = 429.0,
                lotSize = 35,
                gmpQuotes = listOf(
                    GmpQuote("S1", 355.0),
                    GmpQuote("S2", 357.0),
                    GmpQuote("S3", 360.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 350.0),
                    GmpHistoryPoint("D-1", 360.0),
                    GmpHistoryPoint("D1", 357.0)
                ),
                subOverall = 2.2,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.UNKNOWN,
                issueSizeCr = 800.0,
                freshIssueCr = 800.0,
                ofsCr = 0.0,
                hotTheme = true
            )
        )
        assertEquals(69, scored.breakdown.totalScore)
        assertEquals(Verdict.APPLY, scored.finalVerdict)
    }

    @Test
    fun calibration_watranaRentals_smeMediumApply62() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "Watrana Rentals",
                symbol = "WATRANA",
                board = "sme",
                exchange = "NSE Emerge",
                businessSummary = "Rentals",
                openDate = "2026-09-20",
                closeDate = "2026-09-22",
                allotmentDate = "2026-09-23",
                listingDate = "2026-09-26",
                stage = BiddingStage.DAY2,
                priceLow = 235.0,
                priceHigh = 245.0,
                lotSize = 600,
                minLotsRetail = 2,
                gmpQuotes = listOf(
                    GmpQuote("S1", 45.0),
                    GmpQuote("S2", 65.0),
                    GmpQuote("S3", 67.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 30.0),
                    GmpHistoryPoint("D-1", 50.0),
                    GmpHistoryPoint("D2", 65.0)
                ),
                subOverall = 12.0,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.UNKNOWN,
                issueSizeCr = 100.0,
                freshIssueCr = 95.0,
                ofsCr = 5.0
            )
        )
        assertEquals(62, scored.breakdown.totalScore)
        assertEquals(Confidence.MEDIUM, scored.confidence)
        assertEquals(Verdict.APPLY, scored.finalVerdict)
    }

    @Test
    fun calibration_ensEnterprises_avoid12DespiteStrongFundamentals() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "ENS Enterprises",
                symbol = "ENS",
                board = "sme",
                exchange = "BSE SME",
                businessSummary = "Services",
                openDate = "2026-10-01",
                closeDate = "2026-10-03",
                allotmentDate = "2026-10-04",
                listingDate = "2026-10-07",
                stage = BiddingStage.DAY2,
                priceLow = 95.0,
                priceHigh = 100.0,
                lotSize = 1200,
                gmpQuotes = listOf(
                    GmpQuote("S1", 0.0),
                    GmpQuote("S2", 0.0),
                    GmpQuote("S3", 0.0)
                ),
                gmpHistory = emptyList(),
                subOverall = 0.63,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.UNKNOWN,
                ronwPct = 59.0,
                peRatio = 15.0
            )
        )
        assertEquals(12, scored.breakdown.totalScore)
        assertEquals(Verdict.AVOID, scored.finalVerdict)
    }

    @Test
    fun calibration_sfcEnvironmental_avoid3() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "SFC Environmental",
                symbol = "SFCENV",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Environment engineering",
                openDate = "2026-10-05",
                closeDate = "2026-10-07",
                allotmentDate = "2026-10-08",
                listingDate = "2026-10-12",
                stage = BiddingStage.DAY2,
                priceLow = 315.0,
                priceHigh = 330.0,
                lotSize = 45,
                gmpQuotes = listOf(
                    GmpQuote("S1", 17.0),
                    GmpQuote("S2", 17.0),
                    GmpQuote("S3", 17.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 32.0),
                    GmpHistoryPoint("D-1", 24.0),
                    GmpHistoryPoint("D2", 17.0)
                ),
                subOverall = 0.14,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.UNKNOWN,
                issueSizeCr = 1000.0,
                freshIssueCr = 220.0,
                ofsCr = 780.0
            )
        )
        assertEquals(3, scored.breakdown.totalScore)
        assertEquals(Verdict.AVOID, scored.finalVerdict)
    }

    @Test
    fun calibration_mahanadiCoalfields_avoidNegative10() {
        val scored = IpoScorer.score(
            IpoRawInput(
                name = "Mahanadi Coalfields",
                symbol = "MAHACOAL",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Coal mining",
                openDate = "2026-10-12",
                closeDate = "2026-10-14",
                allotmentDate = "2026-10-15",
                listingDate = "2026-10-17",
                stage = BiddingStage.DAY2,
                priceLow = 129.0,
                priceHigh = 136.0,
                lotSize = 110,
                gmpQuotes = listOf(
                    GmpQuote("S1", 2.0),
                    GmpQuote("S2", 2.0),
                    GmpQuote("S3", 2.0)
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("D-2", 22.0),
                    GmpHistoryPoint("D-1", 10.0),
                    GmpHistoryPoint("D2", 2.0)
                ),
                subOverall = 0.38,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.SMALL,
                issueSizeCr = 8981.0,
                freshIssueCr = 0.0,
                ofsCr = 8981.0
            )
        )
        assertEquals(-10, scored.breakdown.totalScore)
        assertEquals(Verdict.AVOID, scored.finalVerdict)
    }

    @Test
    fun overrides_negativeGmpAndLowConfidenceWork() {
        val negGmp = IpoScorer.score(
            IpoRawInput(
                name = "NegTest",
                symbol = "NEG",
                board = "mainboard",
                exchange = "NSE",
                businessSummary = "Test",
                openDate = "2026-12-21",
                closeDate = "2026-12-23",
                allotmentDate = "2026-12-24",
                listingDate = "2026-12-28",
                stage = BiddingStage.DAY2,
                priceLow = 95.0,
                priceHigh = 100.0,
                lotSize = 100,
                gmpQuotes = listOf(GmpQuote("S1", -5.0), GmpQuote("S2", -4.0), GmpQuote("S3", -6.0)),
                gmpHistory = emptyList(),
                subOverall = 15.0,
                subQib = null,
                subNii = null,
                subRetail = null,
                anchorStrength = AnchorStrength.STRONG,
                hotTheme = true,
                ronwPct = 30.0,
                patGrowthPct = 30.0
            )
        )
        assertEquals(Verdict.AVOID, negGmp.finalVerdict)
        assertTrue(negGmp.overrideReasons.any { it.contains("Negative GMP") })
    }
}
