package com.iporadar.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iporadar.app.domain.GmpHistoryPoint
import com.iporadar.app.domain.IpoScorer
import com.iporadar.app.domain.ScoreBreakdown
import com.iporadar.app.domain.Verdict
import com.iporadar.app.ui.theme.VerdictColors

@Composable
fun VerdictPill(
    verdict: Verdict,
    label: String = verdict.label,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = VerdictColors.colorsFor(verdict)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
fun MetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ScoreRow(label: String, points: Int, maxLabel: String, modifier: Modifier = Modifier) {
    val barColor = when {
        points > 0 -> Color(0xFF059669)
        points < 0 -> Color(0xFFDC2626)
        else -> MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${if (points > 0) "+" else ""}$points  ($maxLabel)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = barColor
        )
    }
}

@Composable
fun ScoreBreakdownCard(breakdown: ScoreBreakdown) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ScoreRow("GMP Level", breakdown.gmpPoints, "0 to 40")
        ScoreRow("GMP Trend (${breakdown.trendLabel})", breakdown.trendPoints, "-8 to +8")
        ScoreRow("Subscription (stage-adjusted)", breakdown.subscriptionPoints, "0 to 25")
        ScoreRow("Anchor Book", breakdown.anchorPoints, "0 to 7")
        ScoreRow("Issue Structure (fresh % / size)", breakdown.structurePoints, "-7 to +3")
        ScoreRow("Fundamentals & Theme", breakdown.fundamentalsPoints, "-3 to +12")
    }
}

@Composable
fun GmpHistorySparkline(
    points: List<GmpHistoryPoint>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        Text(
            text = "Not enough day-wise GMP history points yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val lineColor = if (isPositive) Color(0xFF059669) else Color(0xFFDC2626)
    val minVal = points.minOf { it.gmpRs }
    val maxVal = points.maxOf { it.gmpRs }
    val span = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            val stepX = size.width / (points.size - 1).coerceAtLeast(1)
            val path = Path()
            val coords = points.mapIndexed { idx, p ->
                val x = idx * stepX
                val y = size.height - (((p.gmpRs - minVal) / span).toFloat() * size.height)
                Offset(x, y)
            }
            coords.forEachIndexed { idx, pt ->
                if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = lineColor, radius = 8f, center = pt)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${points.first().date}: ₹${IpoScorer.fmtNum(points.first().gmpRs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Peak: ₹${IpoScorer.fmtNum(maxVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${points.last().date}: ₹${IpoScorer.fmtNum(points.last().gmpRs)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
