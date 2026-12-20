package com.iporadar.app.data.repository

import android.content.Context
import com.iporadar.app.data.local.*
import com.iporadar.app.data.remote.GeminiResearchProvider
import com.iporadar.app.data.remote.IpoResearchProvider
import com.iporadar.app.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ScanOutcome(
    val success: Boolean,
    val message: String,
    val alertsToSend: List<ScoredIpo> = emptyList(),
    val totalCount: Int = 0
)

class IpoRepository(
    context: Context,
    private val provider: IpoResearchProvider = GeminiResearchProvider()
) {
    private val db = IpoDatabase.getInstance(context)
    private val dao = db.ipoDao()
    val settingsStore = SettingsStore(context)

    val rankedIposFlow: Flow<List<ScoredIpo>> = dao.observeAll().map { entities ->
        IpoScorer.rank(entities.map(IpoMappers::toScored))
    }

    val scanMetaFlow: Flow<ScanMetaEntity?> = dao.observeScanMeta()

    fun observeIpo(id: String): Flow<ScoredIpo?> = dao.observeById(id).map { entity ->
        entity?.let(IpoMappers::toScored)
    }

    suspend fun clearSavedIpos() {
        dao.clearAll()
    }

    suspend fun runScan(notify: Boolean = true): ScanOutcome {
        val settings = settingsStore.getSettings()
        if (settings.usePaidSearchGrounding && !settings.hasApiKey) {
            val msg = "Paid Search Grounding requires a Gemini API key, or turn it OFF in Settings for 100% Free Mode."
            dao.saveScanMeta(
                ScanMetaEntity(
                    lastScanEpochMs = System.currentTimeMillis(),
                    status = "MISSING_KEY",
                    message = msg,
                    modelUsed = settings.activeModel,
                    foundCount = 0
                )
            )
            return ScanOutcome(false, msg)
        }

        val result = provider.fetchLiveIpos(settings)
        if (result.isFailure) {
            val errMsg = result.exceptionOrNull()?.message ?: "Scan failed due to an unknown error."
            dao.saveScanMeta(
                ScanMetaEntity(
                    lastScanEpochMs = System.currentTimeMillis(),
                    status = "ERROR",
                    message = errMsg,
                    modelUsed = settings.activeModel,
                    foundCount = 0
                )
            )
            return ScanOutcome(false, errMsg)
        }

        val payload = result.getOrThrow()
        // Hard local filter matching user preference (Mainboard-only by default)
        val filtered = payload.ipos.filter { raw ->
            settings.includeSme || !raw.board.trim().equals("sme", ignoreCase = true)
        }

        val existingMap = dao.getAll().associateBy { it.id }
        val scoredList = IpoScorer.rank(filtered.map { IpoScorer.score(it) })
        val alerts = mutableListOf<ScoredIpo>()
        val toSave = mutableListOf<IpoEntity>()

        for (item in scoredList) {
            val existing = existingMap[item.id]
            val verdictChanged = existing != null && existing.lastNotifiedVerdictKey != item.finalVerdict.name
            val movedToFinalDay = existing != null &&
                existing.lastNotifiedStageKey != BiddingStage.FINAL.name &&
                item.input.stage == BiddingStage.FINAL
            val isNew = existing == null

            val wantsAlert = notify &&
                item.finalVerdict != Verdict.CLOSED &&
                (settings.notifyAllVerdicts || item.finalVerdict.isPositive) &&
                (isNew || verdictChanged || movedToFinalDay)

            val lastVerdict = if (wantsAlert) {
                alerts += item
                item.finalVerdict.name
            } else {
                existing?.lastNotifiedVerdictKey
            }

            val lastStage = if (wantsAlert) {
                item.input.stage.name
            } else {
                existing?.lastNotifiedStageKey
            }

            toSave += IpoMappers.toEntity(
                scored = item,
                lastNotifiedVerdictKey = lastVerdict,
                lastNotifiedStageKey = lastStage
            )
        }

        if (toSave.isNotEmpty()) {
            dao.upsertAll(toSave)
        }

        val scopeLabel = if (settings.includeSme) "Mainboard + SME" else "Mainboard"
        val statusMsg = if (scoredList.isEmpty()) {
            "No open or upcoming $scopeLabel IPOs right now."
        } else {
            "Analyzed ${scoredList.size} $scopeLabel IPO(s) · ${alerts.size} new alert(s)."
        }

        dao.saveScanMeta(
            ScanMetaEntity(
                lastScanEpochMs = System.currentTimeMillis(),
                status = "OK",
                message = statusMsg,
                modelUsed = payload.modelUsed,
                foundCount = scoredList.size
            )
        )

        return ScanOutcome(
            success = true,
            message = statusMsg,
            alertsToSend = alerts,
            totalCount = scoredList.size
        )
    }

    companion object {
        /** Sample calibration IPO (Mahanadi Coalfields AVOID case from rubric Section 13) for testing notifications without spending API quota. */
        fun sampleAvoidIpo(): ScoredIpo = IpoScorer.score(
            IpoRawInput(
                name = "Mahanadi Coalfields (Sample Test)",
                symbol = "MAHACOAL",
                board = "mainboard",
                exchange = "NSE/BSE",
                businessSummary = "Coal India subsidiary (historical calibration test case — NOT live data).",
                openDate = "2026-10-12",
                closeDate = "2026-10-14",
                allotmentDate = "2026-10-15",
                listingDate = "2026-10-17",
                stage = BiddingStage.DAY2,
                priceLow = 129.0,
                priceHigh = 136.0,
                lotSize = 110,
                minLotsRetail = 1,
                gmpQuotes = listOf(
                    GmpQuote("Tracker A", 2.0, "https://www.investorgain.com", "Sample"),
                    GmpQuote("Tracker B", 2.0, "https://www.ipowatch.in", "Sample"),
                    GmpQuote("Tracker C", 3.0, "https://www.chittorgarh.com", "Sample")
                ),
                gmpHistory = listOf(
                    GmpHistoryPoint("Day -2", 22.0),
                    GmpHistoryPoint("Day -1", 12.0),
                    GmpHistoryPoint("Day 1", 6.0),
                    GmpHistoryPoint("Day 2", 2.0)
                ),
                subOverall = 0.38,
                subQib = 0.05,
                subNii = 0.22,
                subRetail = 0.61,
                subAsOf = "Day 2 (Sample)",
                anchorStrength = AnchorStrength.SMALL,
                issueSizeCr = 8981.0,
                freshIssueCr = 0.0,
                ofsCr = 8981.0,
                redFlagsNote = "Pure OFS mega-issue with collapsing GMP",
                sources = listOf(
                    SourceLink("Sample Calibration Case (Rubric §13)", "https://www.chittorgarh.com")
                ),
                isSample = true
            )
        )
    }
}
