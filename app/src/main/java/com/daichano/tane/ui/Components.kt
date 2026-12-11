package com.daichano.tane.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daichano.sumi.Dot
import com.daichano.sumi.Sumi
import com.daichano.sumi.SumiButton
import com.daichano.sumi.SumiButtonVariant
import com.daichano.sumi.SumiDivider
import com.daichano.sumi.SumiIcons
import com.daichano.sumi.SumiTag
import com.daichano.sumi.SumiTone
import com.daichano.sumi.TaskCheck
import com.daichano.tane.data.State
import com.daichano.tane.data.Task

/** セクションの見出し(折りたためないもの)。 */
@Composable
fun SectionLabel(text: String, overdue: Boolean = false) {
    Text(
        text,
        style = Sumi.type.label,
        color = if (overdue) Tn.overdue else Tn.text,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

/**
 * 折りたためる見出し(期限切れ / 今日 / 完了)。件数を横に出す。
 * 一覧(LazyColumn)の中で使うので、開閉の状態は呼ぶ側が持つ。
 */
@Composable
fun FoldHeader(title: String, count: Int, open: Boolean, overdue: Boolean = false, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(Sumi.radius.sm))
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (open) "開いています" else "閉じています" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Sumi.spacing.s2),
    ) {
        Icon(
            SumiIcons.ChevronDown,
            contentDescription = null,
            tint = Tn.muted,
            modifier = Modifier.size(14.dp).rotate(if (open) 0f else -90f),
        )
        Text(title, style = Sumi.type.label, color = if (overdue) Tn.overdue else Tn.text)
        Text("$count", style = Sumi.type.numeric, color = Tn.muted)
    }
}

/** 丸いチェック(sumi の TaskCheck)。 */
@Composable
fun CheckCircle(done: Boolean, onToggle: () -> Unit) {
    TaskCheck(
        checked = done,
        onCheckedChange = { onToggle() },
        label = if (done) "未完了に戻す" else "完了にする",
    )
}

/** 一覧の1行。カードにせず、下に細い線。 */
@Composable
fun TaskRow(task: Task, overdue: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val done = task.state == State.DONE
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 丸の左端を文字の左端にそろえる(44dp の枠の中に 22dp の丸)
            Box(Modifier.offset(x = (-11).dp)) { CheckCircle(done, onToggle) }
            Column(
                Modifier
                    .weight(1f)
                    .offset(x = (-5).dp)
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    task.name.ifEmpty { "(名前なし)" },
                    style = Sumi.type.list,
                    color = if (done) Tn.faint else Tn.text,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = dueText(task)
                val showSource = task.source == "Claude" || task.source == "fumi"
                if (!done && (sub.isNotEmpty() || task.isLocal || task.isEvent || showSource)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (task.isEvent) Dot(Tn.event)
                        val meta = listOf(sub, if (task.isLocal) "送信待ち" else "").filter { it.isNotEmpty() }.joinToString(" ・ ")
                        if (meta.isNotEmpty()) {
                            Text(meta, style = Sumi.type.caption, color = if (overdue) Tn.overdue else Tn.muted)
                        }
                        if (showSource) SourceBadge(task.source)
                    }
                }
            }
        }
        SumiDivider(Modifier.padding(start = 28.dp))
    }
}

/** 出どころの小さな札(Claude / fumi)。 */
@Composable
fun SourceBadge(source: String) {
    val tone = when (source) {
        "Claude" -> SumiTone.Accent
        "fumi" -> SumiTone.Info
        else -> SumiTone.Neutral
    }
    SumiTag(source, tone = tone)
}

/** 塗りのボタン(琥珀)。1画面に1つ。 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    SumiButton(text, onClick = onClick, modifier = modifier, enabled = enabled)
}

/** 枠線のボタン。 */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    SumiButton(text, onClick = onClick, modifier = modifier, enabled = enabled, variant = SumiButtonVariant.Outlined)
}

/** 選べる札(期日・書き込み先など)。選択中は琥珀の枠と淡い地。 */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Sumi.radius.sm)
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (selected) Tn.selected else Tn.bg.copy(alpha = 0f))
            .border(1.dp, if (selected) Tn.accent else Tn.line, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Sumi.type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) Tn.text else Tn.muted,
            maxLines = 1,
        )
    }
}

@Composable
fun Note(text: String, color: androidx.compose.ui.graphics.Color = Tn.muted) {
    Text(text, style = Sumi.type.caption, color = color)
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.padding(top = h.dp))
