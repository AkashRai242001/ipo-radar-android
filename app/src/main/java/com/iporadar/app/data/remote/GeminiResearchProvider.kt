package com.iporadar.app.data.remote

import com.iporadar.app.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiResearchProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()
) : IpoResearchProvider {

    override suspend fun fetchLiveIpos(settings: ScanSettings): Result<ResearchResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val apiKey = settings.geminiApiKey.trim()
                require(apiKey.isNotEmpty()) {
                    "Missing Gemini API key. Open Settings and save your Gemini Pro API key first."
                }
                val model = settings.activeModel
                val endpoint =
                    "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

                val payload = JSONObject()
                    .put(
                        "system_instruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    GeminiPromptBuilder.buildSystemPrompt(settings.includeSme)
                                )
                            )
                        )
                    )
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put(
                                    "parts",
                                    JSONArray().put(
                                        JSONObject().put(
                                            "text",
                                            GeminiPromptBuilder.buildUserPrompt(settings.includeSme)
                                        )
                                    )
                                )
                        )
                    )
                    .put(
                        "tools",
                        JSONArray().put(JSONObject().put("google_search", JSONObject()))
                    )
                    .put(
                        "generationConfig",
                        JSONObject().put("temperature", 0.1)
                    )

                val request = Request.Builder()
                    .url(endpoint)
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body.string()
                    if (!response.isSuccessful) {
                        val apiErr = runCatching {
                            JSONObject(bodyStr).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("")
                        val friendly = when (response.code) {
                            401, 403 -> "API key rejected or billing/search grounding not enabled for $model (${response.code}). $apiErr"
                            404 -> "Model '$model' not found (404). Try another model in Settings. $apiErr"
                            429 -> "Rate limit / quota reached (429). Try fewer checks/day or Gemini 4 Hydrogen. $apiErr"
                            else -> "Gemini API error ${response.code}: ${apiErr.ifBlank { bodyStr.take(220) }}"
                        }
                        throw IllegalStateException(friendly.trim())
                    }

                    val root = JSONObject(bodyStr)
                    val candidates = root.optJSONArray("candidates")
                        ?: throw IllegalStateException("Gemini returned no candidates.")
                    if (candidates.length() == 0) {
                        throw IllegalStateException("Gemini returned an empty candidate list.")
                    }

                    val candidate = candidates.getJSONObject(0)
                    val textParts = StringBuilder()
                    val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)
                            // Skip internal thought tokens emitted by reasoning models
                            if (part.optBoolean("thought", false)) continue
                            val t = part.optString("text", "")
                            if (t.isNotEmpty()) textParts.append(t)
                        }
                    }

                    val groundingSources = extractGroundingSources(candidate)
                    val jsonBlock = extractJsonObject(textParts.toString())
                        ?: throw IllegalStateException(
                            "Could not parse structured JSON from Gemini response. Preview: ${textParts.toString().take(200)}"
                        )

                    val parsedRoot = JSONObject(jsonBlock)
                    val iposArray = parsedRoot.optJSONArray("ipos") ?: JSONArray()
                    val parsedList = mutableListOf<IpoRawInput>()
                    for (i in 0 until iposArray.length()) {
                        val obj = iposArray.optJSONObject(i) ?: continue
                        val parsed = parseIpoObject(obj, groundingSources)
                        if (parsed != null) {
                            parsedList += parsed
                        }
                    }

                    ResearchResult(
                        ipos = parsedList,
                        modelUsed = model,
                        groundingSources = groundingSources
                    )
                }
            }
        }

    private fun extractGroundingSources(candidate: JSONObject): List<SourceLink> {
        val result = mutableListOf<SourceLink>()
        val seen = mutableSetOf<String>()
        val chunks = candidate.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
            ?: return emptyList()
        for (i in 0 until chunks.length()) {
            val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
            val uri = web.optString("uri", "").trim()
            if (uri.startsWith("http") && seen.add(uri)) {
                val title = web.optString("title", uri).ifBlank { uri }
                result += SourceLink(title = title, url = uri)
            }
        }
        return result
    }

    private fun parseIpoObject(obj: JSONObject, groundingSources: List<SourceLink>): IpoRawInput? {
        val name = obj.optString("name", "").trim()
        val priceHigh = optDoubleOrNull(obj, "priceHigh") ?: return null
        if (name.isEmpty() || priceHigh <= 0.0) return null

        val symbol = obj.optString("symbol", "").trim().ifEmpty {
            name.uppercase().replace(Regex("[^A-Z0-9]"), "").take(10)
        }
        val boardRaw = obj.optString("board", "mainboard").trim().lowercase()
        val board = if (boardRaw.contains("sme") || boardRaw.contains("emerge")) "sme" else "mainboard"

        val lotSize = obj.optInt("lotSize", 0).coerceAtLeast(1)
        val minLots = obj.optInt("minLotsRetail", if (board == "sme") 2 else 1).coerceAtLeast(1)

        val quotes = buildList {
            val arr = obj.optJSONArray("gmpQuotes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val q = arr.optJSONObject(i) ?: continue
                    val valRs = optDoubleOrNull(q, "gmpRs") ?: continue
                    add(
                        GmpQuote(
                            source = q.optString("source", "Tracker").ifBlank { "Tracker" },
                            gmpRs = valRs,
                            url = q.optString("url", ""),
                            asOf = q.optString("asOf", "")
                        )
                    )
                }
            }
        }

        val history = buildList {
            val arr = obj.optJSONArray("gmpHistory")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val h = arr.optJSONObject(i) ?: continue
                    val valRs = optDoubleOrNull(h, "gmpRs") ?: continue
                    add(
                        GmpHistoryPoint(
                            date = h.optString("date", ""),
                            gmpRs = valRs
                        )
                    )
                }
            }
        }

        val ownSources = buildList {
            val seen = mutableSetOf<String>()
            val arr = obj.optJSONArray("sources")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val url = s.optString("url", "").trim()
                    if (url.startsWith("http") && seen.add(url)) {
                        add(SourceLink(s.optString("title", url).ifBlank { url }, url))
                    }
                }
            }
            // Merge verified Google Search grounding URLs when model omitted links
            if (size < 3) {
                groundingSources.forEach { g ->
                    if (size < 8 && seen.add(g.url)) add(g)
                }
            }
        }

        return IpoRawInput(
            name = name,
            symbol = symbol,
            board = board,
            exchange = obj.optString("exchange", if (board == "sme") "NSE Emerge" else "NSE/BSE"),
            businessSummary = obj.optString("businessSummary", ""),
            openDate = obj.optString("openDate", ""),
            closeDate = obj.optString("closeDate", ""),
            allotmentDate = obj.optString("allotmentDate", ""),
            listingDate = obj.optString("listingDate", ""),
            stage = BiddingStage.fromRaw(obj.optString("stage", "upcoming")),
            priceLow = optDoubleOrNull(obj, "priceLow"),
            priceHigh = priceHigh,
            lotSize = lotSize,
            minLotsRetail = minLots,
            gmpQuotes = quotes,
            gmpHistory = history,
            subOverall = optDoubleOrNull(obj, "subOverall"),
            subQib = optDoubleOrNull(obj, "subQib"),
            subNii = optDoubleOrNull(obj, "subNii"),
            subRetail = optDoubleOrNull(obj, "subRetail"),
            subAsOf = obj.optString("subAsOf", ""),
            anchorStrength = AnchorStrength.fromRaw(obj.optString("anchorStrength", "unknown")),
            anchorAmountCr = optDoubleOrNull(obj, "anchorAmountCr"),
            anchorNames = obj.optString("anchorNames", ""),
            issueSizeCr = optDoubleOrNull(obj, "issueSizeCr"),
            freshIssueCr = optDoubleOrNull(obj, "freshIssueCr"),
            ofsCr = optDoubleOrNull(obj, "ofsCr"),
            patGrowthPct = optDoubleOrNull(obj, "patGrowthPct"),
            ronwPct = optDoubleOrNull(obj, "ronwPct"),
            peRatio = optDoubleOrNull(obj, "peRatio"),
            peerMedianPe = optDoubleOrNull(obj, "peerMedianPe"),
            lossOrNegativeOcf = obj.optBoolean("lossOrNegativeOcf", false),
            hotTheme = obj.optBoolean("hotTheme", false),
            redFlagsNote = obj.optString("redFlagsNote", ""),
            dataOlderThan24h = obj.optBoolean("dataOlderThan24h", false),
            weekendStale = obj.optBoolean("weekendStale", false),
            sources = ownSources
        )
    }

    private fun optDoubleOrNull(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.optDouble(key, Double.NaN)
        return if (value.isNaN() || value.isInfinite()) null else value
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun extractJsonObject(raw: String): String? {
            val cleaned = raw.trim()
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = cleaned.indexOf('{')
            if (start < 0) return null
            var depth = 0
            var inString = false
            var escaped = false
            for (i in start until cleaned.length) {
                val c = cleaned[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (c == '{') depth++
                    if (c == '}') {
                        depth--
                        if (depth == 0) return cleaned.substring(start, i + 1)
                    }
                }
            }
            return null
        }
    }
}
