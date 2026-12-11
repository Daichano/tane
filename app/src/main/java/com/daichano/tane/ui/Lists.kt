package com.daichano.tane.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daichano.tane.data.Kind
import com.daichano.tane.data.State
import com.daichano.tane.data.Task
import java.time.LocalDate

/** 今日:期限切れ・今日・今日完了したもの。 */
@Composable
fun TodayScreen(tasks: List<Task>, onToggle: (Task) -> Unit, onOpen: (Task) -> Unit) {
    val today = LocalDate.now()
    val todo = tasks.filter { it.state == State.TODO }
    val overdue = todo.filter { d -> d.dueDate?.isBefore(today) == true }.sortedBy { it.start }
    val due = todo.filter { it.dueDate == today }.sortedWith(compareBy({ !it.isTimed }, { it.start }))
    val doneToday = tasks.filter {
        it.state == State.DONE && it.kind == Kind.TASK && Task.parseDate(it.editedAt) == today
    }
    if (overdue.isEmpty() && due.isEmpty() && doneToday.isEmpty()) {
        Empty("今日のやることはありません", "右下の + で追加できます")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        section("期限切れ", overdue, true, onToggle, onOpen)
        section("今日", due, false, onToggle, onOpen)
        section("完了 ${doneToday.size}", doneToday, false, onToggle, onOpen)
    }
}

/** すべて:やるものを期日順に。 */
@Composable
fun AllScreen(tasks: List<Task>, onToggle: (Task) -> Unit, onOpen: (Task) -> Unit) {
    val today = LocalDate.now()
    val todo = tasks.filter { it.state == State.TODO }.sortedWith(compareBy({ it.dueDate ?: LocalDate.MAX }, { it.start }))
    if (todo.isEmpty()) {
        Empty("やることはありません", "右下の + で追加できます")
        return
    }
    val overdue = todo.filter { it.dueDate?.isBefore(today) == true }
    val now = todo.filter { it.dueDate == today }
    val tomorrow = todo.filter { it.dueDate == today.plusDays(1) }
    val later = todo.filter { d -> d.dueDate?.isAfter(today.plusDays(1)) == true }
    val none = todo.filter { it.dueDate == null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        section("期限切れ", overdue, true, onToggle, onOpen)
        section("今日", now, false, onToggle, onOpen)
        section("明日", tomorrow, false, onToggle, onOpen)
        section("それ以降", later, false, onToggle, onOpen)
        section("期日なし", none, false, onToggle, onOpen)
    }
}

private fun LazyListScope.section(
    label: String,
    list: List<Task>,
    overdue: Boolean,
    onToggle: (Task) -> Unit,
    onOpen: (Task) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "h-$label") { SectionLabel(label, overdue) }
    items(list, key = { it.id }) { t ->
        TaskRow(t, overdue = overdue, onToggle = { onToggle(t) }, onOpen = { onOpen(t) })
    }
}

@Composable
fun Empty(title: String, sub: String) {
    Box(Modifier.fillMaxWidth().padding(top = 80.dp)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Tn.sub)
            Note(sub)
        }
    }
}
