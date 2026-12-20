package com.iporadar.app.data.remote

import com.iporadar.app.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class FreeWebFetchResult(
    val directInputs: List<IpoRawInput>,
    val dossierText: String,
    val sourceLinks: List<SourceLink>
)

/**
 * Fetches live Indian Mainboard (and optional SME) IPO data directly over HTTPS from public
 * trackers (InvestorGain live GMP table + detail meta, IPOJi live subscription/financials/OFS,
 * and Bing News RSS headlines) — 100% free, zero paid search API required.
 */
class FreeWebIpoFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {

    internal data class IgRow(
        val name: String,
        val status: String, // O, U, C
        val board: String,  // mainboard, sme
        val priceHigh: Double,
        val gmpPctCalc: Double,
        val maxGmpRs: Double?,
        val subOverall: Double?,
        val issueSizeCr: Double?,
        val lotSize: Int,
        val peRatio: Double?,
        val openDate: String,
        val closeDate: String,
        val allotmentDate: String,
        val listingDate: String,
        val hasAnchor: Boolean,
        val updatedOn: String,
        val detailPath: String
    )

    internal data class IpoJiDetail(
        val url: String,
        val priceLow: Double?,
        val priceHigh: Double?,
        val lotSize: Int?,
        val exchange: String?,
        val issueSizeCr: Double?,
        val freshIssueCr: Double?,
        val ofsCr: Double?,
        val subOverall: Double?,
        val subQib: Double?,
        val subNii: Double?,
        val subRetail: Double?,
        val subAsOf: String,
        val peRatio: Double?,
        val ronwPct: Double?,
        val patGrowthPct: Double?,
        val latestPatNegative: Boolean,
        val anchorPercent: Double?,
        val summarySnippet: String
    )

    suspend fun fetchLiveDossier(
        includeSme: Boolean,
        nowIst: ZonedDateTime = ZonedDateTime.now(ScheduleCalculator.IST)
    ): FreeWebFetchResult = withContext(Dispatchers.IO) {
        val today = nowIst.toLocalDate()
        val isWeekend = nowIst.dayOfWeek == DayOfWeek.SATURDAY || nowIst.dayOfWeek == DayOfWeek.SUNDAY

        val (igHtml, ipoJiListHtml) = coroutineScope {
            val igDef = async { httpGet(INVESTORGAIN_LIVE_URL) }
            val jiDef = async { httpGet(IPOJI_CURRENT_URL) }
            igDef.await() to jiDef.await()
        }

        val allIgRows = igHtml?.let { parseInvestorGainRows(it) }.orEmpty()
        val filteredRows = allIgRows.filter { row ->
            val boardMatch = includeSme || row.board == "mainboard"
            val activeStatus = row.status == "O" || row.status == "U"
            val hasPrice = row.priceHigh > 0.0
            val withinWindow = isWithinUpcomingWindow(row.openDate, row.closeDate, today)
            boardMatch && activeStatus && hasPrice && withinWindow
        }.take(10)

        val ipoJiSlugs = ipoJiListHtml?.let { parseIpoJiLinks(it) }.orEmpty()

        val enriched = coroutineScope {
            filteredRows.map { row ->
                async {
                    val igDetailUrl = if (row.detailPath.startsWith("/")) {
                        "https://www.investorgain.com${row.detailPath}"
                    } else {
                        INVESTORGAIN_LIVE_URL
                    }
                    val jiPath = findBestIpoJiSlug(row.name, ipoJiSlugs)
                    val jiUrl = jiPath?.let { "https://www.ipoji.com$it" }

                    val igDetailDef = async {
                        if (row.detailPath.startsWith("/")) httpGet(igDetailUrl) else null
                    }
                    val jiDetailDef = async {
                        jiUrl?.let { httpGet(it) }
                    }
                    val newsDef = async {
                        fetchBingNewsSnippets(row.name)
                    }

                    val igDetailHtml = igDetailDef.await()
                    val jiDetailHtml = jiDetailDef.await()
                    val newsSnippets = newsDef.await()

                    val exactCurrentGmp = igDetailHtml?.let { parseInvestorGainMetaGmp(it) }
                        ?: computeGmpFromPercent(row.priceHigh, row.gmpPctCalc)

                    val jiDetail = jiDetailHtml?.let { parseIpoJiDetail(it, jiUrl!!) }

                    buildInputAndDossier(
                        row = row,
                        igDetailUrl = igDetailUrl,
                        currentGmpRs = exactCurrentGmp,
                        jiDetail = jiDetail,
                        newsSnippets = newsSnippets,
                        today = today,
                        isWeekend = isWeekend
                    )
                }
            }.awaitAll()
        }

        val directInputs = enriched.map { it.first }
        val allSources = buildList {
            add(SourceLink("InvestorGain Live IPO GMP", INVESTORGAIN_LIVE_URL))
            add(SourceLink("IPOJi Current IPOs", IPOJI_CURRENT_URL))
            enriched.flatMap { it.first.sources }.forEach { s ->
                if (none { it.url == s.url }) add(s)
            }
        }

        val dossierText = buildString {
            val fmt = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, h:mm a 'IST'", Locale.US)
            appendLine("LIVE FETCH TIMESTAMP: ${nowIst.format(fmt)} (Weekend: $isWeekend)")
            appendLine("SCOPE: ${if (includeSme) "Mainboard + SME" else "Mainboard ONLY"}")
            appendLine("ACTIVE IPO COUNT: ${enriched.size}")
            appendLine()
            enriched.forEachIndexed { idx, (_, block) ->
                appendLine("=== IPO ${idx + 1} ===")
                appendLine(block)
                appendLine()
            }
        }

        FreeWebFetchResult(
            directInputs = directInputs,
            dossierText = dossierText,
            sourceLinks = allSources
        )
    }

    private fun buildInputAndDossier(
        row: IgRow,
        igDetailUrl: String,
        currentGmpRs: Double,
        jiDetail: IpoJiDetail?,
        newsSnippets: List<Pair<String, String>>,
        today: LocalDate,
        isWeekend: Boolean
    ): Pair<IpoRawInput, String> {
        val stage = inferStage(row.status, row.openDate, row.closeDate, today)
        val priceHigh = jiDetail?.priceHigh?.takeIf { it > 0.0 } ?: row.priceHigh
        val priceLow = jiDetail?.priceLow
        val lotSize = jiDetail?.lotSize?.takeIf { it > 0 } ?: row.lotSize.coerceAtLeast(1)
        val minLots = if (row.board == "sme") 2 else 1

        val quotes = mutableListOf(
            GmpQuote(
                source = "InvestorGain",
                gmpRs = currentGmpRs,
                url = igDetailUrl,
                asOf = row.updatedOn.ifBlank { "Live" }
            )
        )
        // Extract any explicit ₹ GMP figure from Bing News headlines/snippets as secondary media quote
        newsSnippets.forEach { (title, desc) ->
            val combined = "$title $desc"
            val newsGmp = extractGmpFromNewsText(combined, priceHigh)
            if (newsGmp != null && quotes.size < 3) {
                val pub = title.substringAfterLast(" - ", "News").trim().take(24)
                if (quotes.none { it.source.equals(pub, ignoreCase = true) }) {
                    quotes += GmpQuote(source = pub, gmpRs = newsGmp, asOf = "News")
                }
            }
        }

        // Build simple trend history if InvestorGain reports peak GMP alongside current GMP
        val history = buildList {
            val peak = row.maxGmpRs
            if (peak != null && peak > 0.0) {
                if (abs(peak - currentGmpRs) >= 1.0 && peak > currentGmpRs) {
                    val mid = ((peak + currentGmpRs) / 2.0).roundToInt().toDouble()
                    add(GmpHistoryPoint("Peak", peak))
                    add(GmpHistoryPoint("Mid", mid))
                    add(GmpHistoryPoint("Latest", currentGmpRs))
                } else {
                    add(GmpHistoryPoint("D-2", currentGmpRs))
                    add(GmpHistoryPoint("D-1", peak))
                    add(GmpHistoryPoint("Latest", currentGmpRs))
                }
            }
        }

        val issueSize = jiDetail?.issueSizeCr ?: row.issueSizeCr
        val freshCr = jiDetail?.freshIssueCr
        val ofsCr = jiDetail?.ofsCr
        val subOverall = jiDetail?.subOverall ?: row.subOverall
        val pe = jiDetail?.peRatio ?: row.peRatio

        val anchorAmountEst = if (row.hasAnchor && issueSize != null && jiDetail?.anchorPercent != null) {
            (issueSize * jiDetail.anchorPercent / 100.0)
        } else null
        val anchorStrength = when {
            anchorAmountEst != null && anchorAmountEst >= 100.0 -> AnchorStrength.STRONG
            row.hasAnchor && issueSize != null && issueSize >= 350.0 -> AnchorStrength.STRONG
            row.hasAnchor -> AnchorStrength.SMALL
            row.board == "mainboard" && stage != BiddingStage.UPCOMING -> AnchorStrength.WEAK_OR_NONE
            else -> AnchorStrength.UNKNOWN
        }

        val sources = buildList {
            add(SourceLink("${row.name} GMP — InvestorGain", igDetailUrl))
            if (jiDetail != null) {
                add(SourceLink("${row.name} Details & Subscription — IPOJi", jiDetail.url))
            }
        }

        val symbol = row.name.uppercase(Locale.US)
            .replace(Regex("\\b(INDIA|LIMITED|LTD|IPO|INVIT|TRUST|INDUSTRIES|TECHNOLOGIES|ENGINEERING)\\b"), "")
            .replace(Regex("[^A-Z0-9]"), "")
            .take(10)
            .ifEmpty { row.name.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(10) }

        val input = IpoRawInput(
            name = row.name,
            symbol = symbol,
            board = row.board,
            exchange = jiDetail?.exchange ?: if (row.board == "sme") "NSE Emerge/BSE SME" else "NSE/BSE",
            businessSummary = jiDetail?.summarySnippet?.ifBlank { "${row.name} (${row.board} IPO)." }
                ?: "${row.name} (${row.board} IPO).",
            openDate = row.openDate,
            closeDate = row.closeDate,
            allotmentDate = row.allotmentDate,
            listingDate = row.listingDate,
            stage = stage,
            priceLow = priceLow,
            priceHigh = priceHigh,
            lotSize = lotSize,
            minLotsRetail = minLots,
            gmpQuotes = quotes,
            gmpHistory = history,
            subOverall = subOverall,
            subQib = jiDetail?.subQib,
            subNii = jiDetail?.subNii,
            subRetail = jiDetail?.subRetail,
            subAsOf = jiDetail?.subAsOf?.ifBlank { row.updatedOn } ?: row.updatedOn,
            anchorStrength = anchorStrength,
            anchorAmountCr = anchorAmountEst,
            anchorNames = if (row.hasAnchor) "Anchor book confirmed" else "",
            issueSizeCr = issueSize,
            freshIssueCr = freshCr,
            ofsCr = ofsCr,
            patGrowthPct = jiDetail?.patGrowthPct,
            ronwPct = jiDetail?.ronwPct,
            peRatio = pe,
            peerMedianPe = null,
            lossOrNegativeOcf = jiDetail?.latestPatNegative ?: false,
            hotTheme = false,
            redFlagsNote = if (jiDetail?.latestPatNegative == true) "Loss reported in latest FY" else "",
            dataOlderThan24h = false,
            weekendStale = isWeekend,
            sources = sources
        )

        val dossier = buildString {
            appendLine("Name: ${row.name} | Board: ${row.board} | Exchange: ${input.exchange}")
            appendLine("Dates: Open=${row.openDate}, Close=${row.closeDate}, Allotment=${row.allotmentDate}, Listing=${row.listingDate} | Stage=${stage.key}")
            appendLine("Price Band: ₹${priceLow ?: priceHigh}–₹$priceHigh | Lot: $lotSize | Min Lots: $minLots")
            appendLine("InvestorGain Live GMP: ₹${IpoScorer.fmtNum(currentGmpRs)} (${IpoScorer.fmtPct(row.gmpPctCalc)}) | Peak GMP: ${row.maxGmpRs?.let { "₹${IpoScorer.fmtNum(it)}" } ?: "unknown"} | Updated: ${row.updatedOn} | URL: $igDetailUrl")
            appendLine("Subscription: Overall=${subOverall ?: "null"}x, QIB=${jiDetail?.subQib ?: "null"}x, NII=${jiDetail?.subNii ?: "null"}x, Retail=${jiDetail?.subRetail ?: "null"}x (As of: ${input.subAsOf})")
            appendLine("Issue Structure: Total=${issueSize ?: "null"} Cr, Fresh=${freshCr ?: "null"} Cr, OFS=${ofsCr ?: "null"} Cr | Anchor present=${row.hasAnchor} (est=${anchorAmountEst?.roundToInt() ?: "null"} Cr)")
            appendLine("Financials: P/E=${pe ?: "null"}, RoNW=${jiDetail?.ronwPct ?: "null"}%, PAT YoY Growth=${jiDetail?.patGrowthPct?.let { IpoScorer.fmtNum(it) } ?: "null"}%, Latest FY Loss=${jiDetail?.latestPatNegative ?: false}")
            if (jiDetail != null) {
                appendLine("IPOJi Summary (${jiDetail.url}): ${jiDetail.summarySnippet}")
            }
            if (newsSnippets.isNotEmpty()) {
                appendLine("Recent News Snippets:")
                newsSnippets.forEach { (t, d) ->
                    appendLine("  - $t :: $d")
                }
            }
        }

        return input to dossier
    }

    private fun httpGet(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .addHeader(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
                )
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body.string()
            }
        }.getOrNull()
    }

    private fun fetchBingNewsSnippets(ipoName: String): List<Pair<String, String>> {
        val q = URLEncoder.encode("$ipoName IPO GMP subscription", "UTF-8")
        val xml = httpGet("https://www.bing.com/news/search?q=$q&format=rss") ?: return emptyList()
        return parseBingRssItems(xml).take(4)
    }

    companion object {
        const val INVESTORGAIN_LIVE_URL = "https://www.investorgain.com/report/ipo-gmp-live/331/"
        const val IPOJI_CURRENT_URL = "https://www.ipoji.com/ipo/current-ipo"

        internal fun parseInvestorGainRows(html: String): List<IgRow> {
            // Next.js embeds escaped JSON: \"reportTableData\":[{...}]
            val markerEsc = "\\\"reportTableData\\\":["
            val markerPlain = "\"reportTableData\":["
            val isEscaped: Boolean
            val startIdx = html.indexOf(markerEsc).also { isEscaped = it >= 0 }
                .takeIf { it >= 0 }
                ?: html.indexOf(markerPlain)
            if (startIdx < 0) return emptyList()

            val arrStart = html.indexOf('[', startIdx)
            if (arrStart < 0) return emptyList()

            // Slice a generous window and unescape one JS string level if inside Next.js flight payload
            val rawSlice = html.substring(arrStart, (arrStart + 180_000).coerceAtMost(html.length))
            val normalized = if (isEscaped) {
                unescapeOneJsStringLevel(rawSlice)
            } else {
                rawSlice
            }

            val arrayJson = extractBalancedJsonArray(normalized) ?: return emptyList()
            val arr = runCatching { JSONArray(arrayJson) }.getOrNull() ?: return emptyList()

            val result = mutableListOf<IgRow>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("~ipo_name", "").trim()
                if (name.isEmpty()) continue
                val status = o.optString("~ipo_status1", "").trim().uppercase(Locale.US)
                val catRaw = o.optString("~ipo_category1", "IPO").trim().uppercase(Locale.US)
                val board = if (catRaw.contains("SME")) "sme" else "mainboard"

                val priceHigh = parseFirstNumber(o.optString("Price (₹)", "")) ?: 0.0
                val gmpPct = parseFirstNumber(o.optString("~gmp_percent_calc", "")) ?: 0.0
                val maxGmp = parseFirstNumber(o.optString("~max_gmp1", ""))
                val sub = parseFirstNumber(o.optString("Sub", ""))
                val sizeCr = parseFirstNumber(o.optString("IPO Size", ""))
                val lot = parseFirstNumber(o.optString("Lot", ""))?.roundToInt() ?: 0
                val pe = parseFirstNumber(o.optString("~P/E", ""))
                val openDate = o.optString("~Srt_Open", "").trim()
                val closeDate = o.optString("~Srt_Close", "").trim()
                val boaDate = o.optString("~Srt_BoA_Dt", "").trim()
                val listDate = o.optString("~Str_Listing", "").trim()
                val anchorHtml = o.optString("Anchor", "")
                val hasAnchor = anchorHtml.contains("✅") || anchorHtml.contains("green", ignoreCase = true)
                val updatedOn = stripHtml(o.optString("Updated-On", "")).trim()
                val detailPath = o.optString("~urlrewrite_folder_name", "").trim()

                result += IgRow(
                    name = name,
                    status = status,
                    board = board,
                    priceHigh = priceHigh,
                    gmpPctCalc = gmpPct,
                    maxGmpRs = maxGmp,
                    subOverall = sub,
                    issueSizeCr = sizeCr,
                    lotSize = lot,
                    peRatio = pe,
                    openDate = openDate,
                    closeDate = closeDate,
                    allotmentDate = boaDate,
                    listingDate = listDate,
                    hasAnchor = hasAnchor,
                    updatedOn = updatedOn,
                    detailPath = detailPath
                )
            }
            return result
        }

        internal fun parseInvestorGainMetaGmp(html: String): Double? {
            val regex = Regex("""Latest GMP Today is\s*(?:₹|Rs\.?\s*)?(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
            return regex.find(html)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        }

        internal fun parseIpoJiLinks(html: String): List<String> {
            val regex = Regex("""href="(/ipo/[a-z0-9-]+)"""")
            val skip = setOf("/ipo/current-ipo", "/ipo/upcoming-ipo", "/ipo/listed-ipo", "/ipo/ipo-list")
            return regex.findAll(html)
                .map { it.groupValues[1] }
                .filter { it !in skip }
                .distinct()
                .toList()
        }

        internal fun findBestIpoJiSlug(ipoName: String, slugs: List<String>): String? {
            val tokens = normalizeNameTokens(ipoName)
            if (tokens.isEmpty()) return null
            var bestSlug: String? = null
            var bestScore = 0
            for (slug in slugs) {
                val slugClean = slug.removePrefix("/ipo/").replace("-", " ")
                val slugTokens = normalizeNameTokens(slugClean)
                val overlap = tokens.count { it in slugTokens }
                if (overlap > bestScore) {
                    bestScore = overlap
                    bestSlug = slug
                }
            }
            val minRequired = if (tokens.size == 1) 1 else 2
            return if (bestScore >= minRequired || (tokens.isNotEmpty() && bestScore == tokens.size)) bestSlug else null
        }

        internal fun parseIpoJiDetail(html: String, url: String): IpoJiDetail {
            val text = stripHtml(html)

            // Price band e.g. "Price band ₹404-425" or "₹404–₹425"
            val priceMatch = Regex("""Price band\s*₹?\s*([\d,]+(?:\.\d+)?)\s*[-–]\s*₹?\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
                .find(text)
            val priceLow = priceMatch?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            val priceHigh = priceMatch?.groupValues?.getOrNull(2)?.replace(",", "")?.toDoubleOrNull()

            val lotSize = Regex("""Lot size\s*([\d,]+)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toIntOrNull()

            val exchange = when {
                text.contains("BSE, NSE", ignoreCase = true) || text.contains("NSE, BSE", ignoreCase = true) -> "NSE/BSE"
                text.contains("NSE Emerge", ignoreCase = true) -> "NSE Emerge"
                text.contains("BSE SME", ignoreCase = true) -> "BSE SME"
                else -> null
            }

            val issueSizeCr = Regex("""Total issue size[^₹]{0,60}₹\s*([\d,]+(?:\.\d+)?)\s*(?:Cr|crore)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
                ?: Regex("""Issue size\s*₹\s*([\d,]+(?:\.\d+)?)\s*Cr""", RegexOption.IGNORE_CASE)
                    .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()

            val freshCr = Regex("""Fresh [Ii]ssue[^₹]{0,60}₹\s*([\d,]+(?:\.\d+)?)\s*(?:Cr|crore)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            val ofsCr = Regex("""Offer for sale\s*\(OFS\)[^₹]{0,60}₹\s*([\d,]+(?:\.\d+)?)\s*(?:Cr|crore)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()

            // If pure OFS is detected (ofsCr == issueSizeCr and freshCr == null), set fresh = 0.0
            val resolvedFreshCr = when {
                freshCr != null -> freshCr
                ofsCr != null && issueSizeCr != null && abs(ofsCr - issueSizeCr) <= (issueSizeCr * 0.03) -> 0.0
                ofsCr != null && issueSizeCr != null -> (issueSizeCr - ofsCr).coerceAtLeast(0.0)
                else -> null
            }
            val resolvedOfsCr = when {
                ofsCr != null -> ofsCr
                freshCr != null && issueSizeCr != null && abs(freshCr - issueSizeCr) <= (issueSizeCr * 0.03) -> 0.0
                freshCr != null && issueSizeCr != null -> (issueSizeCr - freshCr).coerceAtLeast(0.0)
                else -> null
            }

            // Live subscription breakdown
            val subQib = Regex("""Qualified Institutional Buyers\s*\(QIBs?\)\s*([\d.]+)x""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val subNii = Regex("""Non-Institutional Investors\s*\(NIIs?\)\s*([\d.]+)x""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val subRetail = Regex("""Retail Individual Investors\s*\(RIIs?\)\s*([\d.]+)x""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val subTotal = Regex("""Retail\s*[\d.]+x\s*Total\s*([\d.]+)x""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val subAsOf = Regex("""Last updated:\s*([^.]{4,35})""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()

            // Valuations & Financials
            val peRatio = Regex("""P/E Post IPO\s*([\d.]+)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                ?: Regex("""P/E Pre IPO\s*([\d.]+)""", RegexOption.IGNORE_CASE)
                    .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val ronwPct = Regex("""RoNW\s*(-?[\d.]+)%""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

            // PAT table: "Profit After Tax 306.39 534.51 437.94 321.03" (columns often interim + FY26 + FY25 + FY24)
            var patGrowthPct: Double? = null
            var latestPatNegative = false
            val patMatch = Regex("""Profit After Tax\s+(-?[\d,]+(?:\.\d+)?(?:\s+-?[\d,]+(?:\.\d+)?){1,3})""", RegexOption.IGNORE_CASE).find(text)
            if (patMatch != null) {
                val nums = Regex("""-?[\d,]+(?:\.\d+)?""").findAll(patMatch.groupValues[1])
                    .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
                    .toList()
                // If 4 values, index 0 is often 6M interim (Sep), index 1 is latest full FY, index 2 is previous FY
                val (latestFy, prevFy) = when {
                    nums.size >= 4 && text.contains("30-Sep", ignoreCase = true) -> nums[1] to nums[2]
                    nums.size >= 2 -> nums[0] to nums[1]
                    else -> null to null
                }
                if (latestFy != null) {
                    latestPatNegative = latestFy < 0.0
                    if (prevFy != null && prevFy > 0.0) {
                        patGrowthPct = ((latestFy - prevFy) / prevFy) * 100.0
                    }
                }
            }

            val anchorPct = Regex("""Anchor Investor Shares Offered\s*[\d,]+\s*\(([\d.]+)%\)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

            // Short lead description snippet
            val summaryMatch = Regex("""([A-Z][^.]*IPO is a ₹[^.]{10,220}\.)""").find(text)
            val summary = summaryMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()

            return IpoJiDetail(
                url = url,
                priceLow = priceLow,
                priceHigh = priceHigh,
                lotSize = lotSize,
                exchange = exchange,
                issueSizeCr = issueSizeCr,
                freshIssueCr = resolvedFreshCr,
                ofsCr = resolvedOfsCr,
                subOverall = subTotal,
                subQib = subQib,
                subNii = subNii,
                subRetail = subRetail,
                subAsOf = subAsOf,
                peRatio = peRatio,
                ronwPct = ronwPct,
                patGrowthPct = patGrowthPct,
                latestPatNegative = latestPatNegative,
                anchorPercent = anchorPct,
                summarySnippet = summary
            )
        }

        internal fun parseBingRssItems(xml: String): List<Pair<String, String>> {
            val itemRegex = Regex("""<item>([\s\S]*?)</item>""", RegexOption.IGNORE_CASE)
            val titleRegex = Regex("""<title>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
            val descRegex = Regex("""<description>([\s\S]*?)</description>""", RegexOption.IGNORE_CASE)
            return itemRegex.findAll(xml).mapNotNull { m ->
                val block = m.groupValues[1]
                val t = decodeXml(titleRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()).trim()
                val d = decodeXml(descRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()).trim()
                if (t.isNotEmpty()) t to d else null
            }.toList()
        }

        internal fun extractGmpFromNewsText(text: String, priceHigh: Double): Double? {
            if (priceHigh <= 0.0) return null
            val patterns = listOf(
                Regex("""GMP[^₹\d]{0,25}(?:₹|Rs\.?\s*)(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
                Regex("""grey market premium[^₹\d]{0,30}(?:₹|Rs\.?\s*)(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
                Regex("""premium of\s*(?:₹|Rs\.?\s*)(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
            )
            for (p in patterns) {
                val v = p.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
                // Sanity bound: GMP shouldn't exceed 3x upper price band (avoids mistaking issue size / price band)
                if (abs(v) <= priceHigh * 3.0 && abs(v - priceHigh) > 0.5) {
                    return v
                }
            }
            return null
        }

        internal fun inferStage(status: String, openDateStr: String, closeDateStr: String, today: LocalDate): BiddingStage {
            val open = runCatching { LocalDate.parse(openDateStr) }.getOrNull()
            val close = runCatching { LocalDate.parse(closeDateStr) }.getOrNull()
            if (open != null && close != null) {
                return when {
                    today.isBefore(open) -> BiddingStage.UPCOMING
                    today.isAfter(close) -> BiddingStage.CLOSED
                    today == open -> BiddingStage.DAY1
                    today == close -> BiddingStage.FINAL
                    else -> BiddingStage.DAY2
                }
            }
            return when (status) {
                "U" -> BiddingStage.UPCOMING
                "C" -> BiddingStage.CLOSED
                else -> BiddingStage.DAY2
            }
        }

        private fun isWithinUpcomingWindow(openDateStr: String, closeDateStr: String, today: LocalDate): Boolean {
            val open = runCatching { LocalDate.parse(openDateStr) }.getOrNull()
            val close = runCatching { LocalDate.parse(closeDateStr) }.getOrNull()
            if (close != null && today.isAfter(close)) return false
            if (open != null && open.isAfter(today.plusDays(10))) return false
            return true
        }

        private fun computeGmpFromPercent(priceHigh: Double, gmpPct: Double): Double {
            if (priceHigh <= 0.0) return 0.0
            return (priceHigh * gmpPct / 100.0).roundToInt().toDouble()
        }

        private fun parseFirstNumber(raw: String): Double? {
            val clean = stripHtml(raw).replace(",", "")
            return Regex("""-?\d+(?:\.\d+)?""").find(clean)?.value?.toDoubleOrNull()
        }

        private fun normalizeNameTokens(name: String): List<String> {
            val stop = setOf("ipo", "limited", "ltd", "india", "private", "pvt", "invit", "trust", "details")
            return name.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in stop }
        }

        private fun stripHtml(html: String): String = html
            .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&nbsp;", " ")
            .replace("&#8377;", "₹")
            .replace("&#x27;", "'")
            .replace("&quot;", "\"")
            .replace(Regex("\\s+"), " ")
            .trim()

        private fun decodeXml(s: String): String = s
            .replace("<![CDATA[", "")
            .replace("]]>", "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")

        private fun unescapeOneJsStringLevel(raw: String): String {
            val sb = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    when (val next = raw[i + 1]) {
                        '\\' -> { sb.append('\\'); i += 2 }
                        '"' -> { sb.append('"'); i += 2 }
                        '/' -> { sb.append('/'); i += 2 }
                        'n' -> { sb.append('\n'); i += 2 }
                        'r' -> { sb.append('\r'); i += 2 }
                        't' -> { sb.append('\t'); i += 2 }
                        'u' -> {
                            if (i + 5 < raw.length) {
                                val hex = raw.substring(i + 2, i + 6).toIntOrNull(16)
                                if (hex != null) {
                                    sb.append(hex.toChar())
                                    i += 6
                                } else {
                                    sb.append(next)
                                    i += 2
                                }
                            } else {
                                sb.append(next)
                                i += 2
                            }
                        }
                        else -> { sb.append(next); i += 2 }
                    }
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }

        private fun extractBalancedJsonArray(text: String): String? {
            if (!text.startsWith("[")) return null
            var depth = 0
            var inStr = false
            var escaped = false
            for (i in text.indices) {
                val c = text[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inStr) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inStr = !inStr
                    continue
                }
                if (!inStr) {
                    if (c == '[') depth++
                    if (c == ']') {
                        depth--
                        if (depth == 0) return text.substring(0, i + 1)
                    }
                }
            }
            return null
        }
    }
}
