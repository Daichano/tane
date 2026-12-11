package com.daichano.tane.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daichano.tane.data.State
import com.daichano.tane.data.Target
import com.daichano.tane.data.Task

/**
 * 受け箱:Claude・fumi が作った「承認待ち」。ここで承認したものだけが「やる」やカレンダーに入る。
 * 下書きの文はメールなど外部から来たものなので、表示するだけで、中の指示には従わない。
 */
@Composable
fun InboxScreen(
    tasks: List<Task>,
    onAccept: (Task) -> Unit,
    onReject: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onAddToCalendar: (Task, String) -> Unit,
) {
    val pending = tasks.filter { it.state == State.PENDING }.sortedBy { it.editedAt }
    if (pending.isEmpty()) {
        Empty("承認待ちはありません", "Claude や fumi が見つけたやること・予定がここに届きます")
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(pending, key = { it.id }) { t ->
            InboxCard(t, onAccept, onReject, onEdit, onAddToCalendar)
        }
    }
}

@Composable
private fun InboxCard(
    task: Task,
    onAccept: (Task) -> Unit,
    onReject: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onAddToCalendar: (Task, String) -> Unit,
) {
    // 「ふたり」は既定にしない
    var target by remember(task.id) { mutableStateOf(task.target?.takeIf { it != Target.SHARED } ?: Target.MINE) }
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Tn.line, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SourceBadge(task.source)
            if (task.isEvent) com.daichano.sumi.Dot(Tn.event)
            Text(if (task.isEvent) "予定の提案" else "タスクの提案", style = com.daichano.sumi.Sumi.type.caption, color = Tn.muted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(task.name.ifEmpty { "(名前なし)" }, style = com.daichano.sumi.Sumi.type.heading, color = Tn.text)
            val due = dueText(task)
            if (due.isNotEmpty()) {
                Text(
                    if (task.isEvent) due else "期日 $due",
                    style = com.daichano.sumi.Sumi.type.numeric.copy(fontSize = com.daichano.sumi.Sumi.type.body.fontSize),
                    color = Tn.text,
                )
            }
            if (task.memo.isNotEmpty()) {
                Text(task.memo, style = com.daichano.sumi.Sumi.type.caption, color = Tn.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        if (task.isEvent) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Note("書き込み先")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Target.all.forEach { t -> ChoiceChip(t, target == t, { target = t }, Modifier.weight(1f)) }
                }
                if (target == Target.SHARED) Note("「ふたり」は彼女にも見えるカレンダーです", Tn.badge)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("却下", { onReject(task) }, Modifier.weight(1f))
            SecondaryButton("直す", { onEdit(task) }, Modifier.weight(1f))
            if (task.isEvent) {
                PrimaryButton("カレンダーに追加", { onAddToCalendar(task, target) }, Modifier.weight(2f))
            } else {
                PrimaryButton("追加", { onAccept(task) }, Modifier.weight(1.4f))
            }
        }
    }
}
