package com.daichano.tane.ui

import androidx.compose.runtime.Composable
import com.daichano.sumi.SumiColors
import com.daichano.sumi.SumiTheme

private val S = SumiColors()

/**
 * tane の色。値はすべて共通デザインシステム sumi のもの(白・灰・黒。色は Claude の提案と警告だけ)。
 * 新しく書く画面では `Sumi.colors` を使う。これは既存の画面のための別名。
 */
object Tn {
    val bg = S.bg
    val surface = S.surface
    val sheet = S.surface
    val nav = S.bg
    val selected = S.accent
    val text = S.textPrimary
    val sub = S.textPrimary
    val muted = S.textSecondary
    val faint = S.textTertiary
    val line = S.outline
    val check = S.textSecondary
    val accent = S.accent
    val onAccent = S.onAccent
    val overdue = S.danger
    val badge = S.accent
    val claudeBg = S.claudeMuted
    val fumi = S.info
    val fumiBg = S.infoMuted
    val event = S.info
}

@Composable
fun TaneTheme(content: @Composable () -> Unit) {
    SumiTheme(content = content)
}
