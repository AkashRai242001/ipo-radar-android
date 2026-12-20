package com.iporadar.app.data.remote

import com.iporadar.app.domain.IpoRawInput
import com.iporadar.app.domain.ScanSettings
import com.iporadar.app.domain.SourceLink

data class ResearchResult(
    val ipos: List<IpoRawInput>,
    val modelUsed: String,
    val groundingSources: List<SourceLink>
)

/**
 * Pluggable LLM research contract. Gemini with Google Search grounding is implemented now;
 * OpenAI or Claude providers can be added later without changing ViewModel, Worker, or Scorer.
 */
interface IpoResearchProvider {
    suspend fun fetchLiveIpos(settings: ScanSettings): Result<ResearchResult>
}
