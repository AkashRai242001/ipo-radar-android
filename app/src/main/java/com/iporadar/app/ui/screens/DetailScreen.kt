package com.iporadar.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iporadar.app.R
import com.iporadar.app.domain.IpoScorer
import com.iporadar.app.domain.ScoredIpo
import com.iporadar.app.domain.Verdict
import com.iporadar.app.ui.components.GmpHistorySparkline
import com.iporadar.app.ui.components.MetricChip
import com.iporadar.app.ui.components.ScoreBreakdownCard
import com.iporadar.app.ui.components.VerdictPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    ipo: ScoredIpo?,
    onBack: () -> Unit
) {
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = ipo?.input?.symbol ?: "IPO Verdict",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (ipo == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("IPO entry not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        val isReject = !ipo.finalVerdict.isPositive && ipo.finalVerdict != Verdict.CLOSED
        val sectionTitle = when {
            isReject -> "Why NOT to apply"
            ipo.finalVerdict == Verdict.CLOSED -> "Closed — summary for record"
            ipo.finalVerdict == Verdict.BORDERLINE -> "Why it is borderline (low conviction)"
            else -> "Why to apply for a listing-day flip"
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ipo.input.isSample) {
                item {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = "SAMPLE TEST ALERT — Historical calibration case (not live market data).",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Hero verdict card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = ipo.input.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${ipo.input.board.uppercase()} · ${ipo.input.exchange} · ${ipo.input.stage.displayLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            VerdictPill(verdict = ipo.finalVerdict, label = ipo.displayVerdict)
                        }

                        if (ipo.input.businessSummary.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = ipo.input.businessSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricChip(
                                label = "SCORE",
                                value = "${ipo.breakdown.totalScore}/100",
                                modifier = Modifier.weight(1f)
                            )
                            MetricChip(
                                label = "MEDIAN GMP",
                                value = "₹${IpoScorer.fmtNum(ipo.medianGmpRs)} (${IpoScorer.fmtPct(ipo.gmpPercent)})",
                                modifier = Modifier.weight(1.3f)
                            )
                            MetricChip(
                                label = "CONFIDENCE",
                                value = ipo.confidence.label,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Prominent WHY / WHY NOT card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isReject) {
                            Color(0xFFDC2626).copy(alpha = 0.08f)
                        } else {
                            Color(0xFF059669).copy(alpha = 0.09f)
                        }
                    )
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isReject) Color(0xFFDC2626) else Color(0xFF059669)
                        )
                        Spacer(Modifier.height(8.dp))
                        ipo.whyBullets.forEach { bullet ->
                            Row(modifier = Modifier.padding(vertical = 3.dp)) {
                                Text(
                                    text = "• ",
                                    fontWeight = FontWeight.Bold,
                                    color = if (isReject) Color(0xFFDC2626) else Color(0xFF059669)
                                )
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (ipo.confidenceReasons.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Confidence notes: " + ipo.confidenceReasons.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Score breakdown
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Scoring Breakdown (Rubric)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        ScoreBreakdownCard(ipo.breakdown)
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total (base: ${ipo.baseVerdict.label})", fontWeight = FontWeight.Bold)
                            Text("${ipo.breakdown.totalScore}/100", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // GMP trend + quotes
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Grey Market Premium (${ipo.input.gmpQuotes.size} source(s))",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Range ₹${IpoScorer.fmtNum(ipo.gmpMinRs)}–₹${IpoScorer.fmtNum(ipo.gmpMaxRs)} · Spread ${IpoScorer.fmtPct(ipo.gmpSpreadPct)}" +
                                if (ipo.input.weekendStale) " · Weekend/holiday stale quote" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        GmpHistorySparkline(
                            points = ipo.input.gmpHistory,
                            isPositive = ipo.medianGmpRs > 0 && ipo.breakdown.trendPoints >= 0
                        )
                        if (ipo.input.gmpQuotes.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(6.dp))
                            ipo.input.gmpQuotes.forEach { q ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(q.source, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "₹${IpoScorer.fmtNum(q.gmpRs)}" +
                                            if (q.asOf.isNotBlank()) "  (${q.asOf})" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Issue math, subscription & dates
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Ticket, Subscription & Dates",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        val lowStr = ipo.input.priceLow?.let { "₹${IpoScorer.fmtNum(it)}–" } ?: ""
                        DetailRow("Price band", "${lowStr}₹${IpoScorer.fmtNum(ipo.input.priceHigh)}")
                        DetailRow("Lot size (min lots)", "${ipo.input.lotSize} (${ipo.input.minLotsRetail} lot)")
                        DetailRow("Min application", "₹${IpoScorer.fmtNum(ipo.minApplicationRs)}")
                        DetailRow("Est. listing price", "₹${IpoScorer.fmtNum(ipo.estimatedListingPrice)}")
                        DetailRow("Est. gain / min app", "₹${IpoScorer.fmtNum(ipo.estGainPerMinAppRs)}")
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        DetailRow(
                            "Subscription",
                            ipo.input.subOverall?.let { "${IpoScorer.fmtNum(it)}x (${ipo.input.subAsOf.ifBlank { ipo.input.stage.displayLabel }})" } ?: "Not available yet"
                        )
                        if (ipo.input.subQib != null || ipo.input.subNii != null || ipo.input.subRetail != null) {
                            DetailRow(
                                "QIB / NII / Retail",
                                "${ipo.input.subQib?.let { "${IpoScorer.fmtNum(it)}x" } ?: "—"} / " +
                                    "${ipo.input.subNii?.let { "${IpoScorer.fmtNum(it)}x" } ?: "—"} / " +
                                    "${ipo.input.subRetail?.let { "${IpoScorer.fmtNum(it)}x" } ?: "—"}"
                            )
                        }
                        ipo.input.issueSizeCr?.let { DetailRow("Issue size", "₹${IpoScorer.fmtNum(it)} Cr") }
                        ipo.freshPct?.let { DetailRow("Fresh issue share", IpoScorer.fmtPct(it)) }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        DetailRow("Open / Close", "${ipo.input.openDate.ifBlank { "TBD" }} → ${ipo.input.closeDate.ifBlank { "TBD" }}")
                        DetailRow("Allotment / Listing", "${ipo.input.allotmentDate.ifBlank { "TBD" }} → ${ipo.input.listingDate.ifBlank { "TBD" }}")
                    }
                }
            }

            // Sources
            if (ipo.input.sources.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = "Sources",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            ipo.input.sources.forEach { src ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { runCatching { uriHandler.openUri(src.url) } }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = src.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        painter = painterResource(R.drawable.ic_open_in_new),
                                        contentDescription = "Open link",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Before you act checklist
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Before you act",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("• Recheck GMP and final-day subscription (especially QIB) before bidding.", style = MaterialTheme.typography.bodySmall)
                        Text("• Mainboard retail: apply 1 lot at cut-off price (1 application per PAN).", style = MaterialTheme.typography.bodySmall)
                        Text("• Approve the UPI mandate before the closing-day cutoff (~5 PM IST).", style = MaterialTheme.typography.bodySmall)
                        Text("• Recheck GMP on listing morning before placing sell orders.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Analysis only, not investment advice; not a SEBI-registered advisor.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
