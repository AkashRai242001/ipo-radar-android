package com.iporadar.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.iporadar.app.domain.Verdict

object VerdictColors {
    val StrongApplyBg = Color(0xFF065F46)
    val StrongApplyFg = Color(0xFFECFDF5)
    val ApplyBg = Color(0xFF059669)
    val ApplyFg = Color(0xFFFFFFFF)
    val BorderlineBg = Color(0xFFD97706)
    val BorderlineFg = Color(0xFFFFFFFF)
    val SkipBg = Color(0xFF475569)
    val SkipFg = Color(0xFFF8FAFC)
    val AvoidBg = Color(0xFFDC2626)
    val AvoidFg = Color(0xFFFFFFFF)
    val ClosedBg = Color(0xFF64748B)
    val ClosedFg = Color(0xFFF1F5F9)

    fun colorsFor(verdict: Verdict): Pair<Color, Color> = when (verdict) {
        Verdict.STRONG_APPLY -> StrongApplyBg to StrongApplyFg
        Verdict.APPLY -> ApplyBg to ApplyFg
        Verdict.BORDERLINE -> BorderlineBg to BorderlineFg
        Verdict.SKIP -> SkipBg to SkipFg
        Verdict.AVOID -> AvoidBg to AvoidFg
        Verdict.CLOSED -> ClosedBg to ClosedFg
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F172A),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF059669),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF062C22),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF062C22),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B)
)

@Composable
fun IpoRadarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
