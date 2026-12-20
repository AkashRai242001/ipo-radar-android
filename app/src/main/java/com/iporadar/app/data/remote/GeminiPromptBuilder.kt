package com.iporadar.app.data.remote

import com.iporadar.app.domain.ScheduleCalculator
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object GeminiPromptBuilder {

    fun buildSystemPrompt(includeSme: Boolean): String {
        val boardScope = if (includeSme) {
            "both Indian Mainboard (NSE/BSE) and SME (NSE Emerge/BSE SME) IPOs"
        } else {
            "ONLY Indian Mainboard (NSE/BSE) IPOs — STRICTLY EXCLUDE SME IPOs (NSE Emerge / BSE SME)"
        }
        return """
You are a factual financial data researcher for Indian IPO listing-day flips.
Use Google Search to gather LIVE, current, source-backed data for $boardScope.

CRITICAL RULES:
1. NEVER invent GMP, subscription, price band, lot size, or financial numbers from memory. If a field cannot be verified from current search results, set it to null (or empty array).
2. Gather at least 3 independent GMP trackers per IPO when available (e.g. investorgain, ipowatch, ipoji, ipopremium, chittorgarh, ipomarket) and list each quote separately in "gmpQuotes". Do NOT average them yourself — the phone app computes the median and spread.
3. Gather day-wise GMP history (oldest to newest, at least 3 points if available) for "gmpHistory".
4. Verify open/close/allotment/listing dates match the CURRENT month and year (ignore past IPOs with similar names).
5. Classify "stage" accurately for today's date in IST: "upcoming", "day1", "day2", "final", or "closed".
6. Output ONLY a valid JSON object matching the schema below. Do NOT wrap it in commentary.
""".trimIndent()
    }

    fun buildUserPrompt(includeSme: Boolean, nowIst: ZonedDateTime = ZonedDateTime.now(ScheduleCalculator.IST)): String {
        val fmt = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, h:mm a 'IST'", Locale.US)
        val isWeekend = nowIst.dayOfWeek == DayOfWeek.SATURDAY || nowIst.dayOfWeek == DayOfWeek.SUNDAY
        val boardLine = if (includeSme) {
            "Include Mainboard and SME IPOs that are currently OPEN or UPCOMING (opening within the next 7 days)."
        } else {
            "Include ONLY Mainboard IPOs (NSE/BSE mainboard) that are currently OPEN or UPCOMING (opening within the next 7 days). Strictly exclude SME IPOs."
        }
        return """
Today is ${nowIst.format(fmt)}. (Weekend: $isWeekend)
$boardLine

Search live sources now for:
- Currently open and upcoming Indian IPO calendar (${nowIst.month.name} ${nowIst.year})
- For EACH matching IPO:
  - Price band (low, high), lot size, min retail lots (usually 1 for mainboard)
  - GMP quotes from 3+ independent trackers today (in INR per share)
  - Day-wise GMP history (oldest to newest)
  - Latest live subscription multiples: overall, QIB, NII, Retail (with timestamp/day)
  - Anchor book size (₹ Cr) and whether ≥2 top-tier MFs/FIIs/insurers participated
  - Total issue size (₹ Cr), fresh issue (₹ Cr), OFS (₹ Cr)
  - Latest FY PAT growth (%), RoNW (%), P/E ratio, peer median P/E, loss/negative operating cash flow flag
  - Whether the sector theme is hot right now (recent peer IPOs listing ≥15% up)
  - Source URLs actually read

Return strictly this JSON structure (use {"ipos": []} if zero matching IPOs are open or opening within 7 days):
{
  "ipos": [
    {
      "name": "Company Full Name",
      "symbol": "TICKER",
      "board": "mainboard",
      "exchange": "NSE/BSE",
      "businessSummary": "One concise sentence about what the company does",
      "openDate": "YYYY-MM-DD",
      "closeDate": "YYYY-MM-DD",
      "allotmentDate": "YYYY-MM-DD",
      "listingDate": "YYYY-MM-DD",
      "stage": "upcoming|day1|day2|final|closed",
      "priceLow": 0,
      "priceHigh": 0,
      "lotSize": 0,
      "minLotsRetail": 1,
      "gmpQuotes": [
        { "source": "InvestorGain", "gmpRs": 0, "url": "https://...", "asOf": "21 Dec 10:15 IST" }
      ],
      "gmpHistory": [
        { "date": "18 Dec", "gmpRs": 0 }
      ],
      "subOverall": null,
      "subQib": null,
      "subNii": null,
      "subRetail": null,
      "subAsOf": "Day 2, 10:20 IST",
      "anchorStrength": "strong|small|unknown|weak_or_none",
      "anchorAmountCr": null,
      "anchorNames": "",
      "issueSizeCr": null,
      "freshIssueCr": null,
      "ofsCr": null,
      "patGrowthPct": null,
      "ronwPct": null,
      "peRatio": null,
      "peerMedianPe": null,
      "lossOrNegativeOcf": false,
      "hotTheme": false,
      "redFlagsNote": "",
      "dataOlderThan24h": false,
      "weekendStale": $isWeekend,
      "sources": [
        { "title": "Source Title", "url": "https://..." }
      ]
    }
  ]
}
""".trimIndent()
    }

    fun buildDossierSystemPrompt(includeSme: Boolean): String {
        val boardScope = if (includeSme) "Mainboard and SME Indian IPOs" else "ONLY Mainboard Indian IPOs (strictly exclude SME)"
        return """
You are a factual financial analyst extracting structured IPO listing-flip inputs from a LIVE web dossier fetched moments ago from Indian IPO trackers (InvestorGain, IPOJi, and recent news).
Scope: $boardScope.

CRITICAL RULES:
1. Base ALL numeric fields (GMP, subscription, price band, lot size, issue size, fresh/OFS, RoNW, P/E, PAT growth) strictly on the provided dossier. NEVER invent numbers from memory.
2. Keep every IPO listed in the dossier (matching the scope) and preserve exact dates, prices, GMP, and subscription values.
3. If news snippets mention additional GMP values in ₹ from another publication, add them as separate items in "gmpQuotes".
4. Write a crisp 1-sentence "businessSummary" for each IPO, evaluate "hotTheme" (true only if sector/news clearly indicates strong recent listing momentum), and fill "redFlagsNote" if pure OFS, high P/E, loss, or weak demand is evident.
5. Output ONLY a valid JSON object matching the requested schema. No markdown commentary.
""".trimIndent()
    }

    fun buildDossierUserPrompt(dossierText: String): String = """
Analyze the live Indian IPO dossier below and return the structured JSON object with key "ipos" (matching the standard IPO Radar schema: name, symbol, board, exchange, businessSummary, openDate, closeDate, allotmentDate, listingDate, stage, priceLow, priceHigh, lotSize, minLotsRetail, gmpQuotes, gmpHistory, subOverall, subQib, subNii, subRetail, subAsOf, anchorStrength, anchorAmountCr, anchorNames, issueSizeCr, freshIssueCr, ofsCr, patGrowthPct, ronwPct, peRatio, peerMedianPe, lossOrNegativeOcf, hotTheme, redFlagsNote, dataOlderThan24h, weekendStale, sources).

LIVE DOSSIER:
$dossierText
""".trimIndent()
}
