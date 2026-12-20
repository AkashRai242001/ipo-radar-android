package com.iporadar.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.iporadar.app.domain.*
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "ipos")
data class IpoEntity(
    @PrimaryKey val id: String,
    val name: String,
    val symbol: String,
    val board: String,
    val exchange: String,
    val businessSummary: String,
    val openDate: String,
    val closeDate: String,
    val allotmentDate: String,
    val listingDate: String,
    val stageKey: String,
    val priceLow: Double?,
    val priceHigh: Double,
    val lotSize: Int,
    val minLotsRetail: Int,
    val gmpQuotesJson: String,
    val gmpHistoryJson: String,
    val subOverall: Double?,
    val subQib: Double?,
    val subNii: Double?,
    val subRetail: Double?,
    val subAsOf: String,
    val anchorStrengthKey: String,
    val anchorAmountCr: Double?,
    val anchorNames: String,
    val issueSizeCr: Double?,
    val freshIssueCr: Double?,
    val ofsCr: Double?,
    val patGrowthPct: Double?,
    val ronwPct: Double?,
    val peRatio: Double?,
    val peerMedianPe: Double?,
    val lossOrNegativeOcf: Boolean,
    val hotTheme: Boolean,
    val redFlagsNote: String,
    val dataOlderThan24h: Boolean,
    val weekendStale: Boolean,
    val sourcesJson: String,
    val totalScore: Int,
    val finalVerdictKey: String,
    val lastNotifiedVerdictKey: String?,
    val lastNotifiedStageKey: String?,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "scan_meta")
data class ScanMetaEntity(
    @PrimaryKey val key: String = "latest",
    val lastScanEpochMs: Long,
    val status: String,
    val message: String,
    val modelUsed: String,
    val foundCount: Int
)

object IpoMappers {
    fun toEntity(
        scored: ScoredIpo,
        lastNotifiedVerdictKey: String?,
        lastNotifiedStageKey: String?
    ): IpoEntity {
        val inp = scored.input
        val quotesArr = JSONArray().apply {
            inp.gmpQuotes.forEach { q ->
                put(
                    JSONObject()
                        .put("source", q.source)
                        .put("gmpRs", q.gmpRs)
                        .put("url", q.url)
                        .put("asOf", q.asOf)
                )
            }
        }
        val historyArr = JSONArray().apply {
            inp.gmpHistory.forEach { h ->
                put(
                    JSONObject()
                        .put("date", h.date)
                        .put("gmpRs", h.gmpRs)
                )
            }
        }
        val sourcesArr = JSONArray().apply {
            inp.sources.forEach { s ->
                put(
                    JSONObject()
                        .put("title", s.title)
                        .put("url", s.url)
                )
            }
        }
        return IpoEntity(
            id = scored.id,
            name = inp.name,
            symbol = inp.symbol,
            board = inp.board,
            exchange = inp.exchange,
            businessSummary = inp.businessSummary,
            openDate = inp.openDate,
            closeDate = inp.closeDate,
            allotmentDate = inp.allotmentDate,
            listingDate = inp.listingDate,
            stageKey = inp.stage.name,
            priceLow = inp.priceLow,
            priceHigh = inp.priceHigh,
            lotSize = inp.lotSize,
            minLotsRetail = inp.minLotsRetail,
            gmpQuotesJson = quotesArr.toString(),
            gmpHistoryJson = historyArr.toString(),
            subOverall = inp.subOverall,
            subQib = inp.subQib,
            subNii = inp.subNii,
            subRetail = inp.subRetail,
            subAsOf = inp.subAsOf,
            anchorStrengthKey = inp.anchorStrength.name,
            anchorAmountCr = inp.anchorAmountCr,
            anchorNames = inp.anchorNames,
            issueSizeCr = inp.issueSizeCr,
            freshIssueCr = inp.freshIssueCr,
            ofsCr = inp.ofsCr,
            patGrowthPct = inp.patGrowthPct,
            ronwPct = inp.ronwPct,
            peRatio = inp.peRatio,
            peerMedianPe = inp.peerMedianPe,
            lossOrNegativeOcf = inp.lossOrNegativeOcf,
            hotTheme = inp.hotTheme,
            redFlagsNote = inp.redFlagsNote,
            dataOlderThan24h = inp.dataOlderThan24h,
            weekendStale = inp.weekendStale,
            sourcesJson = sourcesArr.toString(),
            totalScore = scored.breakdown.totalScore,
            finalVerdictKey = scored.finalVerdict.name,
            lastNotifiedVerdictKey = lastNotifiedVerdictKey,
            lastNotifiedStageKey = lastNotifiedStageKey,
            updatedAtEpochMs = scored.updatedAtEpochMs
        )
    }

    fun toScored(entity: IpoEntity): ScoredIpo {
        val quotes = buildList {
            runCatching {
                val arr = JSONArray(entity.gmpQuotesJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        GmpQuote(
                            source = o.optString("source", "Tracker"),
                            gmpRs = o.optDouble("gmpRs", 0.0),
                            url = o.optString("url", ""),
                            asOf = o.optString("asOf", "")
                        )
                    )
                }
            }
        }
        val history = buildList {
            runCatching {
                val arr = JSONArray(entity.gmpHistoryJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        GmpHistoryPoint(
                            date = o.optString("date", ""),
                            gmpRs = o.optDouble("gmpRs", 0.0)
                        )
                    )
                }
            }
        }
        val sources = buildList {
            runCatching {
                val arr = JSONArray(entity.sourcesJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url", "")
                    if (url.startsWith("http")) {
                        add(SourceLink(o.optString("title", url), url))
                    }
                }
            }
        }
        val stage = runCatching { BiddingStage.valueOf(entity.stageKey) }.getOrDefault(BiddingStage.UPCOMING)
        val anchor = runCatching { AnchorStrength.valueOf(entity.anchorStrengthKey) }.getOrDefault(AnchorStrength.UNKNOWN)

        val input = IpoRawInput(
            name = entity.name,
            symbol = entity.symbol,
            board = entity.board,
            exchange = entity.exchange,
            businessSummary = entity.businessSummary,
            openDate = entity.openDate,
            closeDate = entity.closeDate,
            allotmentDate = entity.allotmentDate,
            listingDate = entity.listingDate,
            stage = stage,
            priceLow = entity.priceLow,
            priceHigh = entity.priceHigh,
            lotSize = entity.lotSize,
            minLotsRetail = entity.minLotsRetail,
            gmpQuotes = quotes,
            gmpHistory = history,
            subOverall = entity.subOverall,
            subQib = entity.subQib,
            subNii = entity.subNii,
            subRetail = entity.subRetail,
            subAsOf = entity.subAsOf,
            anchorStrength = anchor,
            anchorAmountCr = entity.anchorAmountCr,
            anchorNames = entity.anchorNames,
            issueSizeCr = entity.issueSizeCr,
            freshIssueCr = entity.freshIssueCr,
            ofsCr = entity.ofsCr,
            patGrowthPct = entity.patGrowthPct,
            ronwPct = entity.ronwPct,
            peRatio = entity.peRatio,
            peerMedianPe = entity.peerMedianPe,
            lossOrNegativeOcf = entity.lossOrNegativeOcf,
            hotTheme = entity.hotTheme,
            redFlagsNote = entity.redFlagsNote,
            dataOlderThan24h = entity.dataOlderThan24h,
            weekendStale = entity.weekendStale,
            sources = sources
        )
        return IpoScorer.score(input, entity.updatedAtEpochMs)
    }
}
