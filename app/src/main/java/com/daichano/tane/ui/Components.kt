package com.daichano.tane.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daichano.tane.data.State
import com.daichano.tane.data.Task

@Composable
fun SectionLabel(text: String, overdue: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = if (overdue) Tn.overdue else Tn.muted,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

/** 丸いチェック。押すと完了 / 未完了を切り替える。 */
@Composable
fun CheckCircle(done: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = if (done) "未完了に戻す" else "完了にする" },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Box(
                Modifier.size(28.dp).background(Tn.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, null, tint = Tn.bg, modifier = Modifier.size(18.dp)) }
        } else {
            Box(Modifier.size(28.dp).border(2.dp, Tn.check, CircleShape))
        }
    }
}

/** 一覧の1行。 */
@Composable
fun TaskRow(task: Task, overdue: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val done = task.state == State.DONE
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (done) Tn.bg else Tn.surface)
            .clickable(onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(done, onToggle)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                task.name.ifEmpty { "(名前なし)" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (done) Tn.faint else Tn.text,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = dueText(task)
            if (!done && (sub.isNotEmpty() || task.isLocal)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.isEvent) {
                        Icon(Icons.Outlined.DateRange, null, tint = Tn.event, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        listOf(sub, if (task.isLocal) "送信待ち" else "").filter { it.isNotEmpty() }.joinToString("・"),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (overdue) Tn.overdue else Tn.muted,
                    )
                }
            }
        }
    }
}

/** 出どころの小さな札(Claude / fumi)。 */
@Composable
fun SourceBadge(source: String) {
    val (fg, bg) = when (source) {
        "Claude" -> Tn.badge to Tn.claudeBg
        "fumi" -> Tn.fumi to Tn.fumiBg
        else -> Tn.muted to Tn.bg
    }
    Text(
        source,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Tn.accent, contentColor = Tn.onAccent),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { Text(text, fontWeight = FontWeight.Bold, maxLines = 1) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Tn.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Tn.sub),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { Text(text, maxLines = 1) }
}

/** 選べる札(期日・書き込み先など)。 */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) Tn.selected else Tn.bg.copy(alpha = 0f))
            .border(if (selected) 2.dp else 1.dp, if (selected) Tn.accent else Tn.line, RoundedCornerShape(22.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (selected) Tn.text else Tn.sub)
    }
}

@Composable
fun Note(text: String, color: androidx.compose.ui.graphics.Color = Tn.muted) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.padding(top = h.dp))
