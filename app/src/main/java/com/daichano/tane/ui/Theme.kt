package com.daichano.tane.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * tane の色。デザイン案(tane 画面案)どおりのダーク。
 * デジタル庁デザインシステムの考え方(コントラスト優先、影でなく面と線で区切る、行の高さ 150%)に合わせる。
 */
object Tn {
    val bg = Color(0xFF121417)
    val surface = Color(0xFF1C1F24)
    val nav = Color(0xFF1A1D21)
    val selected = Color(0xFF1E2A40)
    val text = Color(0xFFF2F3F5)
    val sub = Color(0xFFD0D4DA)
    val muted = Color(0xFFA7ADB5)
    val faint = Color(0xFF8B9199)
    val line = Color(0xFF3A3F47)
    val check = Color(0xFF6B7280)
    val accent = Color(0xFFA8C5FF)
    val onAccent = Color(0xFF0B1A3A)
    val overdue = Color(0xFFFFB4A8)
    val badge = Color(0xFFFFC857)
    val claudeBg = Color(0xFF2E2A1F)
    val fumi = Color(0xFFFFA8D0)
    val fumiBg = Color(0xFF2F1F28)
    val event = Color(0xFFC9B8FF)
}

private val scheme = darkColorScheme(
    primary = Tn.accent,
    onPrimary = Tn.onAccent,
    secondary = Tn.accent,
    onSecondary = Tn.onAccent,
    background = Tn.bg,
    onBackground = Tn.text,
    surface = Tn.bg,
    onSurface = Tn.text,
    surfaceVariant = Tn.surface,
    onSurfaceVariant = Tn.muted,
    surfaceContainer = Tn.surface,
    surfaceContainerLow = Tn.surface,
    surfaceContainerHigh = Tn.surface,
    surfaceContainerHighest = Tn.surface,
    surfaceContainerLowest = Tn.bg,
    inverseSurface = Tn.sub,
    inverseOnSurface = Tn.bg,
    inversePrimary = Tn.onAccent,
    outline = Tn.line,
    outlineVariant = Tn.line,
    error = Tn.overdue,
    secondaryContainer = Tn.selected,
    onSecondaryContainer = Tn.text,
    primaryContainer = Tn.selected,
    onPrimaryContainer = Tn.text,
    tertiaryContainer = Tn.selected,
    onTertiaryContainer = Tn.text,
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = (size * 1.5f).sp, fontWeight = weight)

private val typography = Typography(
    displaySmall = style(32, FontWeight.Bold),
    headlineMedium = style(24, FontWeight.Bold),
    headlineSmall = style(20, FontWeight.Bold),
    titleLarge = style(20, FontWeight.Bold),
    titleMedium = style(17, FontWeight.Medium),
    titleSmall = style(14, FontWeight.Bold),
    bodyLarge = style(16),
    bodyMedium = style(15),
    bodySmall = style(13),
    labelLarge = style(15, FontWeight.Bold),
    labelMedium = style(13),
    labelSmall = style(12),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun TaneTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
