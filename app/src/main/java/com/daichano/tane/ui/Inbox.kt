package com.daichano.tane.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daichano.sumi.ProposalCard
import com.daichano.sumi.Sumi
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
        itemsIndexed(pending, key = { _, t -> t.id }) { i, t ->
            InboxCard(t, i == 0, onAccept, onReject, onEdit, onAddToCalendar)
        }
    }
}

@Composable
private fun InboxCard(
    task: Task,
    first: Boolean,
    onAccept: (Task) -> Unit,
    onReject: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onAddToCalendar: (Task, String) -> Unit,
) {
    // 「ふたり」は既定にしない
    var target by remember(task.id) { mutableStateOf(task.target?.takeIf { it != Target.SHARED } ?: Target.MINE) }
    ProposalCard(
        kind = (if (task.isEvent) "予定" else "タスク") + if (task.source == "fumi") "、fumi から" else "",
        title = task.name.ifEmpty { "(名前なし)" },
        reason = task.memo.ifEmpty { "メモはありません" },
        onAccept = { if (task.isEvent) onAddToCalendar(task, target) else onAccept(task) },
        onDismiss = { onReject(task) },
        onEdit = { onEdit(task) },
        primary = first,
        acceptLabel = "追加",
    ) {
        val due = dueText(task)
        if (due.isNotEmpty()) {
            Text(if (task.isEvent) due else "期日 $due", style = Sumi.type.list, color = Tn.text)
        }
        if (task.isEvent) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Note("追加すると、このカレンダーに書き込みます")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Target.all.forEach { t -> ChoiceChip(t, target == t, { target = t }, Modifier.weight(1f)) }
                }
                if (target == Target.SHARED) Note("「ふたり」は彼女にも見えるカレンダーです", Tn.text)
            }
        }
    }
}
